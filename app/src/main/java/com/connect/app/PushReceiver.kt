package com.connect.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra("type") ?: return
        val callId = intent.getStringExtra("call_id")
        if (type == "call_ended") {
            if (callId != null) NotificationManagerCompat.from(context).cancel(callId.hashCode())
            return
        }
        if (type != "message" && type != "call") return

        val isCall = type == "call"
        ensureNotificationChannels(context)
        val title = intent.getStringExtra("notification_title") ?: if (isCall) "שיחה נכנסת" else "קונקט"
        val body = intent.getStringExtra("notification_body") ?: if (isCall) "יש לך שיחה נכנסת" else "קיבלת הודעה חדשה"
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("push_type", type)
            intent.getStringExtra("conversation_id")?.let { putExtra("conversation_id", it) }
            callId?.let { putExtra("call_id", it) }
            intent.getStringExtra("caller_id")?.let { putExtra("caller_id", it) }
            intent.getStringExtra("media_type")?.let { putExtra("media_type", it) }
        }
        val requestCode = (callId ?: intent.getStringExtra("conversation_id") ?: type).hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context, requestCode, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, if (isCall) "connect_calls_v4" else "connect_messages_v3")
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
        if (isCall) builder.setFullScreenIntent(pendingIntent, true)
        if (!isCall) builder.setTimeoutAfter(48L * 60L * 60L * 1000L)
        try {
            NotificationManagerCompat.from(context).notify(requestCode, builder.build())
        } catch (_: SecurityException) {
            // Notification permission may not have been granted yet.
        }
    }

    private fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val messages = NotificationChannel(
            "connect_messages_v3", "הודעות", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "התראות על הודעות חדשות — עוצמת הודעות נפרדת מעוצמת צלצול שיחות"
            setSound(
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build()
            )
            enableVibration(true)
        }
        val calls = NotificationChannel(
            "connect_calls_v4", "שיחות", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "צלצול שיחות נכנסות — משתמש בעוצמת הצלצול של הטלפון"
            enableVibration(true)
            setSound(
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
            )
        }
        manager.createNotificationChannels(listOf(messages, calls))
    }
}
