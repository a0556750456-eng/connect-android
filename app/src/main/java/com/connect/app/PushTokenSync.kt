package com.connect.app

import android.app.Activity
import android.content.Context
import com.connect.app.data.PushTokenRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.pushy.sdk.Pushy
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object PushTokenSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun register(context: Context, token: String) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        scope.launch {
            runCatching { PushTokenRepository().registerCurrentDevice(token) }
        }
    }

    fun sync(context: Context) {
        val activityContext = context as? Activity ?: context
        scope.launch {
            runCatching {
                val token = withContext(Dispatchers.IO) { Pushy.register(activityContext) }
                PushTokenRepository().registerPushyDevice(token)
            }
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                runCatching {
                    val token = FirebaseMessaging.getInstance().token.awaitToken()
                    PushTokenRepository().registerCurrentDevice(token)
                }
            }
        }
    }

    private suspend fun com.google.android.gms.tasks.Task<String>.awaitToken(): String =
        suspendCancellableCoroutine { continuation ->
            addOnCompleteListener { task ->
                if (!continuation.isActive) return@addOnCompleteListener
                if (task.isSuccessful) continuation.resume(task.result)
                else continuation.resumeWithException(task.exception ?: IllegalStateException("FCM token unavailable"))
            }
        }
}
