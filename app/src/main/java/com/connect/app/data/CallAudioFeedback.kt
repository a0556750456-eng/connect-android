package com.connect.app.data

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build

/**
 * Local audible feedback for the call screen.
 * Incoming calls use the system ringtone; outgoing calls use the standard ringback tone.
 */
object CallAudioFeedback {
    private var incomingRingtone: Ringtone? = null
    private var outgoingTone: ToneGenerator? = null

    @Synchronized
    fun startIncoming(context: Context) {
        stopIncoming()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        val ringtone = runCatching { RingtoneManager.getRingtone(context.applicationContext, uri) }.getOrNull()
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ringtone.isLooping = true
        incomingRingtone = ringtone
        runCatching { ringtone.play() }
    }

    @Synchronized
    fun stopIncoming() {
        runCatching { incomingRingtone?.stop() }
        incomingRingtone = null
    }

    @Synchronized
    fun startOutgoing() {
        stopOutgoing()
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_RING, 80) }.getOrNull() ?: return
        outgoingTone = tone
        runCatching { tone.startTone(ToneGenerator.TONE_SUP_RINGTONE) }
    }

    @Synchronized
    fun stopOutgoing() {
        runCatching { outgoingTone?.stopTone() }
        runCatching { outgoingTone?.release() }
        outgoingTone = null
    }
}
