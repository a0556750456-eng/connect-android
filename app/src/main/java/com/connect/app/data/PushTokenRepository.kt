package com.connect.app.data

import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.resume

@Serializable
private data class FcmPushDevice(
    @SerialName("user_id") val userId: String,
    @SerialName("fcm_token") val fcmToken: String,
    val platform: String = "android"
)

@Serializable
private data class PushyPushDevice(
    @SerialName("user_id") val userId: String,
    @SerialName("pushy_token") val pushyToken: String,
    val platform: String = "android"
)

class PushTokenRepository {
    private val client get() = SupabaseProvider.client

    suspend fun registerPushyDevice(token: String) {
        require(token.isNotBlank()) { "אסימון Pushy אינו תקין" }
        val userId = client.auth.currentSessionOrNull()?.user?.id
            ?: error("צריך להתחבר כדי לרשום התראות")
        client.postgrest["push_devices"].delete {
            filter {
                eq("user_id", userId)
                eq("pushy_token", token)
            }
        }
        client.postgrest["push_devices"].insert(
            PushyPushDevice(userId = userId, pushyToken = token)
        )
    }

    suspend fun registerCurrentDevice(token: String) {
        require(token.isNotBlank()) { "אסימון ההתראות אינו תקין" }
        val userId = client.auth.currentSessionOrNull()?.user?.id
            ?: error("צריך להתחבר כדי לרשום התראות")
        client.postgrest["push_devices"].delete {
            filter {
                eq("user_id", userId)
                eq("fcm_token", token)
            }
        }
        client.postgrest["push_devices"].insert(
            FcmPushDevice(userId = userId, fcmToken = token)
        )
    }

    suspend fun unregisterPushyDevice(token: String) {
        if (!SupabaseProvider.isConfigured || token.isBlank()) return
        val userId = client.auth.currentSessionOrNull()?.user?.id ?: return
        client.postgrest["push_devices"].delete {
            filter {
                eq("user_id", userId)
                eq("pushy_token", token)
            }
        }
    }

    suspend fun unregisterCurrentDevice() {
        if (!SupabaseProvider.isConfigured) return
        val userId = client.auth.currentSessionOrNull()?.user?.id ?: return
        val token = runCatching {
            suspendCancellableCoroutine<String?> { continuation ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (!continuation.isActive) return@addOnCompleteListener
                    continuation.resume(if (task.isSuccessful) task.result else null)
                }
            }
        }.getOrNull()
        if (token != null) {
            client.postgrest["push_devices"].delete {
                filter {
                    eq("user_id", userId)
                    eq("fcm_token", token)
                }
            }
        }
    }
}
