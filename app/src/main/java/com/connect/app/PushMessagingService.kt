package com.connect.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PushMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        PushTokenSync.register(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"] ?: return
        if (type == "call_ended") {
            val callId = data["call_id"] ?: return
            NotificationManagerCompat.from(this).cancel(callId.hashCode())
            return
        }
        if (type != "message" && type != "call") return

        val isCall = type == "call"
        val title = data["notification_title"] ?: if (isCall) "שיחה נכנסת" else "קונקט"
        val body = data["notification_body"] ?: if (isCall) "יש לך שיחה נכנסת" else "קיבלת הודעה חדשה"
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("push_type", type)
            data["conversation_id"]?.let { putExtra("conversation_id", it) }
            data["call_id"]?.let { putExtra("call_id", it) }
            data["caller_id"]?.let { putExtra("caller_id", it) }
            data["media_type"]?.let { putExtra("media_type", it) }
        }
        val requestCode = (data["call_id"] ?: data["conversation_id"] ?: type).hashCode()
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notificationId = requestCode
        val builder = NotificationCompat.Builder(
            this,
            if (isCall) "connect_calls_v3" else "connect_messages_v2"
        )
            .setSmallIcon(if (isCall) android.R.drawable.sym_call_incoming else android.R.drawable.sym_action_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(!isCall)
            .setOngoing(isCall)
            .setCategory(if (isCall) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(if (isCall) 90_000L else 48L * 60L * 60L * 1000L)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)

        if (isCall) {
            builder.setFullScreenIntent(pendingIntent, true)
            builder.addAction(
                android.R.drawable.sym_action_call,
                "מענה / פתיחת שיחה",
                pendingIntent
            )
        }
        try {
            NotificationManagerCompat.from(this).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Android 13+ may block notifications until the user grants permission.
        }
    }
}
