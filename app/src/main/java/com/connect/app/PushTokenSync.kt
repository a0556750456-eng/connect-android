package com.connect.app

import android.content.Context
import com.connect.app.data.PushTokenRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object PushTokenSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun sync(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) register(context, task.result)
        }
    }

    fun register(context: Context, token: String) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        scope.launch {
            runCatching { PushTokenRepository().registerCurrentDevice(token) }
        }
    }
}
