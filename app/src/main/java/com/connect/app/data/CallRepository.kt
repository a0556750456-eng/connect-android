package com.connect.app.data

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import java.time.Instant
import java.util.UUID

@Serializable
data class CallSession(
    val id: String,
    @SerialName("caller_id") val callerId: String,
    @SerialName("callee_id") val calleeId: String,
    @SerialName("media_type") val mediaType: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("answered_at") val answeredAt: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String
)

@Serializable
data class CallSignal(
    val id: String,
    @SerialName("call_id") val callId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("recipient_id") val recipientId: String,
    @SerialName("signal_type") val signalType: String,
    val payload: JsonObject,
    @SerialName("created_at") val createdAt: String
)

@Serializable
private data class NewCallSession(
    val id: String,
    @SerialName("caller_id") val callerId: String,
    @SerialName("callee_id") val calleeId: String,
    @SerialName("media_type") val mediaType: String
)

@Serializable
private data class NewCallSignal(
    @SerialName("call_id") val callId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("recipient_id") val recipientId: String,
    @SerialName("signal_type") val signalType: String,
    val payload: JsonObject = buildJsonObject { }
)

/**
 * Supabase-backed call signaling. Media itself is exchanged peer-to-peer by WebRTC;
 * this repository only coordinates call state and SDP/ICE signaling messages.
 */
class CallRepository {
    private val client get() = SupabaseProvider.client
    private val currentUserId get() = client.auth.currentSessionOrNull()?.user?.id
        ?: error("צריך להתחבר מחדש לחשבון")

    fun currentUserId(): String? = client.auth.currentSessionOrNull()?.user?.id

    suspend fun startCall(otherUserId: String, mediaType: String): String {
        require(mediaType == "audio" || mediaType == "video") { "סוג השיחה אינו נתמך" }
        require(otherUserId.isNotBlank() && otherUserId != currentUserId) {
            "לא ניתן להתקשר לחשבון הזה"
        }
        val callId = UUID.randomUUID().toString()
        client.postgrest["call_sessions"].insert(
            NewCallSession(
                id = callId,
                callerId = currentUserId,
                calleeId = otherUserId,
                mediaType = mediaType
            )
        )
        return callId
    }

    suspend fun incomingCalls(): List<CallSession> =
        client.postgrest["call_sessions"].select(
            columns = Columns.list("id, caller_id, callee_id, media_type, status, created_at, answered_at, ended_at, expires_at")
        ) {
            filter {
                eq("callee_id", currentUserId)
                eq("status", "ringing")
                gt("expires_at", Instant.now().toString())
            }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(10)
        }.decodeList<CallSession>()

    suspend fun getCall(callId: String): CallSession? =
        client.postgrest["call_sessions"].select(
            columns = Columns.list("id, caller_id, callee_id, media_type, status, created_at, answered_at, ended_at, expires_at")
        ) {
            filter { eq("id", callId) }
            limit(1)
        }.decodeList<CallSession>().firstOrNull()

    suspend fun setCallStatus(callId: String, status: String) {
        require(status in setOf("accepted", "rejected", "busy", "cancelled", "ended", "missed")) {
            "מצב השיחה אינו תקין"
        }
        client.postgrest["call_sessions"].update({
            set("status", status)
            if (status == "accepted") set("answered_at", Instant.now().toString())
            if (status in setOf("ended", "rejected", "busy", "cancelled", "missed")) {
                set("ended_at", Instant.now().toString())
            }
        }) {
            filter {
                eq("id", callId)
                neq("status", "ended")
            }
        }
    }

    suspend fun sendSignal(
        call: CallSession,
        signalType: String,
        payload: JsonObject = buildJsonObject { }
    ) {
        require(signalType in setOf("offer", "answer", "ice_candidate", "hangup", "reject", "busy")) {
            "סוג אות השיחה אינו נתמך"
        }
        val me = currentUserId
        val recipient = when (me) {
            call.callerId -> call.calleeId
            call.calleeId -> call.callerId
            else -> error("אין לך הרשאה להשתתף בשיחה הזאת")
        }
        client.postgrest["call_signals"].insert(
            NewCallSignal(
                callId = call.id,
                senderId = me,
                recipientId = recipient,
                signalType = signalType,
                payload = payload
            )
        )
    }

    suspend fun loadSignals(callId: String): List<CallSignal> =
        client.postgrest["call_signals"].select(
            columns = Columns.list("id, call_id, sender_id, recipient_id, signal_type, payload, created_at")
        ) {
            filter {
                eq("call_id", callId)
                eq("recipient_id", currentUserId)
            }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(300)
        }.decodeList<CallSignal>()

    suspend fun observeCallSignals(callId: String, onSignals: suspend (List<CallSignal>) -> Unit) {
        val channel = client.realtime.channel("call-signals-$callId-$currentUserId") {}
        val changes = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "call_signals"
            filter("call_id", FilterOperator.EQ, callId)
        }
        // Collect the change flow before joining the channel. The Kotlin Realtime
        // client registers Postgres listeners when the flow is collected.
        val fallback = flow {
            while (true) {
                delay(1_000L)
                emit(Unit)
            }
        }
        coroutineScope {
            val collector = launch(start = CoroutineStart.UNDISPATCHED) {
                kotlinx.coroutines.flow.merge(changes.map { Unit }, fallback).collect {
                    onSignals(loadSignals(callId))
                }
            }
            try {
                try {
                    channel.subscribe()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    // Keep the one-second database fallback alive if Realtime cannot join.
                    Log.w("ConnectCalls", "Call signaling Realtime unavailable; using polling", error)
                }
                onSignals(loadSignals(callId))
                collector.join()
            } finally {
                collector.cancel()
                runCatching { channel.unsubscribe() }
            }
        }
    }

    suspend fun observeIncomingCalls(onCallsChanged: suspend (List<CallSession>) -> Unit) {
        val channel = client.realtime.channel("incoming-calls-$currentUserId") {}
        val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "call_sessions"
            filter("callee_id", FilterOperator.EQ, currentUserId)
        }
        val updates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "call_sessions"
            filter("callee_id", FilterOperator.EQ, currentUserId)
        }
        // Start collecting before joining so the Postgres listeners are part of
        // the Realtime subscription. Polling remains available if the join fails.
        val fallback = flow {
            while (true) {
                delay(2_500L)
                emit(Unit)
            }
        }
        coroutineScope {
            val collector = launch(start = CoroutineStart.UNDISPATCHED) {
                kotlinx.coroutines.flow.merge(
                    inserts.map { Unit },
                    updates.map { Unit },
                    fallback
                ).collect {
                    onCallsChanged(incomingCalls())
                }
            }
            try {
                try {
                    channel.subscribe()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("ConnectCalls", "Incoming-call Realtime unavailable; using polling", error)
                }
                onCallsChanged(incomingCalls())
                collector.join()
            } finally {
                collector.cancel()
                runCatching { channel.unsubscribe() }
            }
        }
    }
}
