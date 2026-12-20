package com.connect.app.data

import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.resume

@Serializable
private data class PushDevice(
    @SerialName("user_id") val userId: String,
    @SerialName("fcm_token") val fcmToken: String,
    val platform: String = "android"
)

class PushTokenRepository {
    private val client get() = SupabaseProvider.client

    suspend fun registerCurrentDevice(token: String) {
        require(token.isNotBlank()) { "אסימון ההתראות אינו תקין" }
        val userId = client.auth.currentSessionOrNull()?.user?.id
            ?: error("צריך להתחבר כדי לרשום התראות")
        // Replace only this account's token row; the database unique key prevents duplicates.
        client.postgrest["push_devices"].delete {
            filter {
                eq("user_id", userId)
                eq("fcm_token", token)
            }
        }
        client.postgrest["push_devices"].insert(
            PushDevice(userId = userId, fcmToken = token)
        )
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
        }.getOrNull() ?: return
        client.postgrest["push_devices"].delete {
            filter {
                eq("user_id", userId)
                eq("fcm_token", token)
            }
        }
    }
}
