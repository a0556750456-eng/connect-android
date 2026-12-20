package com.connect.app.data

import android.util.Log
import com.connect.app.BuildConfig
import org.webrtc.PeerConnection

/**
 * ICE servers shared by both audio and video call transports.
 *
 * TURN credentials are injected only at build time from local.properties or
 * GitHub Actions secrets. They must never be committed to source control.
 */
object CallIceServers {
    private const val TAG = "ConnectCallICE"

    fun create(): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
        )

        val urls = BuildConfig.TURN_SERVER_URLS
            .split(';')
            .map { it.trim() }
            .filter { it.startsWith("turn:", ignoreCase = true) || it.startsWith("turns:", ignoreCase = true) }
            .distinct()
        val username = BuildConfig.TURN_SERVER_USERNAME
        val credential = BuildConfig.TURN_SERVER_CREDENTIAL

        if (urls.isNotEmpty() && username.isNotBlank() && credential.isNotBlank()) {
            urls.forEach { url ->
                servers += PeerConnection.IceServer.builder(url)
                    .setUsername(username)
                    .setPassword(credential)
                    .createIceServer()
            }
            Log.i(TAG, "Configured ${urls.size} TURN relay endpoint(s)")
        } else {
            Log.w(TAG, "No TURN credentials configured; calls may fail across restrictive NAT/mobile networks")
        }

        return servers
    }
}
