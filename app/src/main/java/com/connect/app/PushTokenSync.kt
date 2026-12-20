package com.connect.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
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
    private const val TAG = "ConnectPush"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun register(context: Context, token: String) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        scope.launch {
            runCatching { PushTokenRepository().registerCurrentDevice(token) }
                .onFailure { Log.e(TAG, "FCM token could not be saved to the account", it) }
        }
    }

    fun sync(context: Context) {
        val activityContext = context.findActivity()
        scope.launch {
            if (activityContext == null) {
                Log.w(TAG, "Pushy registration skipped: an Activity context is required for Android notification permission handling")
            } else {
                runCatching {
                    val preferences = activityContext.getSharedPreferences("connect_push_tokens", Context.MODE_PRIVATE)
                    val previousToken = preferences.getString("pushy_token", null)
                    if (!previousToken.isNullOrBlank()) {
                        runCatching { PushTokenRepository().unregisterPushyDevice(previousToken) }
                    }
                    val token = withContext(Dispatchers.IO) { Pushy.register(activityContext) }
                    PushTokenRepository().registerPushyDevice(token)
                    preferences.edit().putString("pushy_token", token).apply()
                    Log.i(TAG, "Pushy device token registered with Connect")
                }.onFailure {
                    Log.e(TAG, "Pushy registration or account sync failed", it)
                }
            }

            if (FirebaseApp.getApps(context).isNotEmpty()) {
                runCatching {
                    val token = FirebaseMessaging.getInstance().token.awaitToken()
                    PushTokenRepository().registerCurrentDevice(token)
                    Log.i(TAG, "FCM device token registered with Connect")
                }.onFailure {
                    Log.e(TAG, "FCM registration or account sync failed", it)
                }
            }
        }
    }

    private fun Context.findActivity(): Activity? {
        var current: Context = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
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
