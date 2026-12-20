package com.connect.app.data

import android.content.Context
import android.media.AudioManager
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.IceCandidate

/**
 * Audio-only WebRTC transport. CallRepository carries the SDP/ICE messages;
 * this class owns the local microphone track and peer connection.
 */
class WebRtcAudioEngine(
    context: Context,
    private val listener: Listener
) : PeerConnection.Observer {

    interface Listener {
        fun onLocalDescription(type: String, sdp: String)
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onConnectionState(state: PeerConnection.IceConnectionState)
        fun onError(message: String)
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val factory: PeerConnectionFactory
    private val audioSource: AudioSource
    private val audioTrack: AudioTrack
    private val peer: PeerConnection
    private var closed = false

    init {
        synchronized(INIT_LOCK) {
            if (!initialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext).createInitializationOptions()
                )
                initialized = true
            }
        }
        factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        audioSource = factory.createAudioSource(MediaConstraints())
        audioTrack = factory.createAudioTrack("connect-microphone", audioSource)
        val config = PeerConnection.RTCConfiguration(
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        ).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        peer = factory.createPeerConnection(config, this)
            ?: throw IllegalStateException("לא ניתן ליצור חיבור WebRTC")
        peer.addTrack(audioTrack, listOf("connect-audio-stream"))
    }

    fun createOffer() {
        checkOpen()
        peer.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) {
                peer.setLocalDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        listener.onLocalDescription("offer", description.description)
                    }
                    override fun onSetFailure(error: String) = listener.onError(error)
                    override fun onCreateSuccess(description: SessionDescription) = Unit
                    override fun onCreateFailure(error: String) = listener.onError(error)
                }, description)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String) = listener.onError(error)
            override fun onSetFailure(error: String) = listener.onError(error)
        }, MediaConstraints())
    }

    fun acceptOfferAndCreateAnswer(offerSdp: String) {
        checkOpen()
        val offer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                peer.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) {
                        peer.setLocalDescription(object : SdpObserver {
                            override fun onSetSuccess() {
                                listener.onLocalDescription("answer", description.description)
                            }
                            override fun onSetFailure(error: String) = listener.onError(error)
                            override fun onCreateSuccess(description: SessionDescription) = Unit
                            override fun onCreateFailure(error: String) = listener.onError(error)
                        }, description)
                    }
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(error: String) = listener.onError(error)
                    override fun onSetFailure(error: String) = listener.onError(error)
                }, MediaConstraints())
            }
            override fun onSetFailure(error: String) = listener.onError(error)
            override fun onCreateSuccess(description: SessionDescription) = Unit
            override fun onCreateFailure(error: String) = listener.onError(error)
        }, offer)
    }

    fun applyAnswer(answerSdp: String) {
        checkOpen()
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() = Unit
            override fun onSetFailure(error: String) = listener.onError(error)
            override fun onCreateSuccess(description: SessionDescription) = Unit
            override fun onCreateFailure(error: String) = listener.onError(error)
        }, SessionDescription(SessionDescription.Type.ANSWER, answerSdp))
    }

    fun addRemoteIceCandidate(sdpMid: String?, sdpMLineIndex: Int, candidate: String) {
        checkOpen()
        peer.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
    }

    fun setMicrophoneEnabled(enabled: Boolean) {
        if (!closed) audioTrack.setEnabled(enabled)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        if (!closed) {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { audioTrack.setEnabled(false) }
        runCatching { peer.close() }
        runCatching { peer.dispose() }
        runCatching { audioTrack.dispose() }
        runCatching { audioSource.dispose() }
        runCatching { factory.dispose() }
        @Suppress("DEPRECATION")
        runCatching { audioManager.isSpeakerphoneOn = false }
    }

    private fun checkOpen() {
        check(!closed) { "השיחה כבר הסתיימה" }
    }

    override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
        listener.onConnectionState(state)
    }
    override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
    override fun onIceCandidate(candidate: IceCandidate) {
        listener.onLocalIceCandidate(candidate)
    }
    override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) = Unit
    override fun onAddStream(stream: org.webrtc.MediaStream) = Unit
    override fun onRemoveStream(stream: org.webrtc.MediaStream) = Unit
    override fun onDataChannel(channel: org.webrtc.DataChannel) = Unit
    override fun onRenegotiationNeeded() = Unit
    override fun onAddTrack(receiver: RtpReceiver, streams: Array<out org.webrtc.MediaStream>) = Unit

    companion object {
        private val INIT_LOCK = Any()
        @Volatile private var initialized = false
    }
}
