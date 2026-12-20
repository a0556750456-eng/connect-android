package com.connect.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/**
 * WebRTC media transport for one-to-one audio and video calls.
 * Supabase is used only for authenticated signaling; media is peer-to-peer.
 */
class WebRtcCallEngine(
    context: Context,
    private val videoEnabled: Boolean,
    private val listener: Listener
) : PeerConnection.Observer {

    interface Listener {
        fun onLocalDescription(type: String, sdp: String)
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onConnectionState(state: PeerConnection.IceConnectionState)
        fun onRemoteVideoTrack(track: VideoTrack)
        fun onError(message: String)
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setOnAudioFocusChangeListener { }
        .build()
    val eglBase: EglBase = EglBase.create()
    private val factory: PeerConnectionFactory
    private val audioSource: AudioSource
    private val audioTrack: AudioTrack
    private var videoSource: VideoSource? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val peer: PeerConnection
    private var closed = false

    init {
        synchronized(INIT_LOCK) {
            if (!initialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .createInitializationOptions()
                )
                initialized = true
            }
        }
        factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        audioSource = factory.createAudioSource(MediaConstraints())
        audioTrack = factory.createAudioTrack("connect-audio", audioSource)

        if (videoEnabled) {
            val enumerator = Camera2Enumerator(appContext)
            val cameraName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull()
                ?: error("לא נמצאה מצלמה זמינה")
            videoCapturer = enumerator.createCapturer(cameraName, null)
                ?: error("לא ניתן להפעיל את המצלמה")
            videoSource = factory.createVideoSource(false)
            surfaceTextureHelper = SurfaceTextureHelper.create(
                "ConnectCameraThread",
                eglBase.eglBaseContext
            )
            videoCapturer!!.initialize(
                surfaceTextureHelper!!,
                appContext,
                videoSource!!.capturerObserver
            )
            videoCapturer!!.startCapture(640, 480, 24)
            localVideoTrack = factory.createVideoTrack("connect-camera", videoSource!!)
        }

        val config = PeerConnection.RTCConfiguration(CallIceServers.create()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        peer = factory.createPeerConnection(config, this)
            ?: throw IllegalStateException("לא ניתן ליצור חיבור WebRTC")
        peer.addTrack(audioTrack, listOf("connect-audio-stream"))
        localVideoTrack?.let { peer.addTrack(it, listOf("connect-video-stream")) }

        val focusResult = audioManager.requestAudioFocus(audioFocusRequest)
        if (focusResult != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.w("ConnectCallAudio", "Audio focus was not granted")
        }
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        setSpeakerEnabled(videoEnabled)
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        checkOpen()
        renderer.init(eglBase.eglBaseContext, null)
        renderer.setEnableHardwareScaler(true)
        renderer.setMirror(true)
        localVideoTrack?.addSink(renderer)
    }

    fun detachLocalRenderer(renderer: SurfaceViewRenderer) {
        runCatching { localVideoTrack?.removeSink(renderer) }
        runCatching { renderer.release() }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        checkOpen()
        renderer.init(eglBase.eglBaseContext, null)
        renderer.setEnableHardwareScaler(true)
        renderer.setMirror(false)
        remoteVideoTrack?.addSink(renderer)
    }

    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        runCatching { remoteVideoTrack?.removeSink(renderer) }
        runCatching { renderer.release() }
    }

    fun createOffer() {
        checkOpen()
        peer.createOffer(descriptionObserver("offer"), MediaConstraints())
    }

    fun acceptOfferAndCreateAnswer(offerSdp: String) {
        checkOpen()
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushRemoteCandidates()
                peer.createAnswer(descriptionObserver("answer"), MediaConstraints())
            }
            override fun onSetFailure(error: String) = listener.onError(error)
            override fun onCreateSuccess(description: SessionDescription) = Unit
            override fun onCreateFailure(error: String) = listener.onError(error)
        }, SessionDescription(SessionDescription.Type.OFFER, offerSdp))
    }

    fun applyAnswer(answerSdp: String) {
        checkOpen()
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushRemoteCandidates()
            }
            override fun onSetFailure(error: String) = listener.onError(error)
            override fun onCreateSuccess(description: SessionDescription) = Unit
            override fun onCreateFailure(error: String) = listener.onError(error)
        }, SessionDescription(SessionDescription.Type.ANSWER, answerSdp))
    }

    fun addRemoteIceCandidate(sdpMid: String?, sdpMLineIndex: Int, candidate: String) {
        if (closed) return
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        if (remoteDescriptionSet) peer.addIceCandidate(ice) else pendingRemoteCandidates += ice
    }

    private fun flushRemoteCandidates() {
        if (closed || !remoteDescriptionSet) return
        pendingRemoteCandidates.forEach { peer.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    fun setMicrophoneEnabled(enabled: Boolean) {
        if (!closed) audioTrack.setEnabled(enabled)
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (!closed) localVideoTrack?.setEnabled(enabled)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        if (closed) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val desiredType = if (enabled) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            } else {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val device = audioManager.availableCommunicationDevices
                .firstOrNull { it.type == desiredType }
            if (device != null) {
                audioManager.setCommunicationDevice(device)
            } else {
                audioManager.clearCommunicationDevice()
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = enabled
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { audioTrack.setEnabled(false) }
        runCatching { localVideoTrack?.setEnabled(false) }
        runCatching { videoCapturer?.stopCapture() }
        runCatching { peer.close() }
        runCatching { peer.dispose() }
        runCatching { videoCapturer?.dispose() }
        runCatching { surfaceTextureHelper?.dispose() }
        runCatching { localVideoTrack?.dispose() }
        runCatching { remoteVideoTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { audioTrack.dispose() }
        runCatching { audioSource.dispose() }
        runCatching { factory.dispose() }
        runCatching { eglBase.release() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        runCatching { audioManager.abandonAudioFocusRequest(audioFocusRequest) }
        @Suppress("DEPRECATION")
        runCatching {
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun descriptionObserver(type: String) = object : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) {
            peer.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    listener.onLocalDescription(type, description.description)
                }
                override fun onSetFailure(error: String) = listener.onError(error)
                override fun onCreateSuccess(description: SessionDescription) = Unit
                override fun onCreateFailure(error: String) = listener.onError(error)
            }, description)
        }
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String) = listener.onError(error)
        override fun onSetFailure(error: String) = listener.onError(error)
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
    override fun onAddTrack(receiver: RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
        (receiver.track() as? VideoTrack)?.let {
            if (remoteVideoTrack !== it) {
                remoteVideoTrack = it
                listener.onRemoteVideoTrack(it)
            }
        }
    }
    override fun onTrack(transceiver: RtpTransceiver) {
        (transceiver.receiver.track() as? VideoTrack)?.let {
            if (remoteVideoTrack !== it) {
                remoteVideoTrack = it
                listener.onRemoteVideoTrack(it)
            }
        }
    }

    companion object {
        private val INIT_LOCK = Any()
        @Volatile private var initialized = false
    }
}
