package com.connect.app.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.consume
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import com.connect.app.data.CallRepository
import com.connect.app.data.CallAudioFeedback
import com.connect.app.data.CallSession
import com.connect.app.data.PublicProfile
import com.connect.app.data.WebRtcCallEngine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import org.webrtc.IceCandidate

@Composable
fun CallsScreen(
    contacts: List<PublicProfile>,
    initialTarget: PublicProfile? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { CallRepository() }
    val scope = rememberCoroutineScope()
    var incoming by remember { mutableStateOf<List<CallSession>>(emptyList()) }
    var active by remember { mutableStateOf<CallSession?>(null) }
    val processedSignalIds = remember(active?.id) { mutableSetOf<String>() }
    var engine by remember { mutableStateOf<WebRtcCallEngine?>(null) }
    var pendingTarget by remember { mutableStateOf<PublicProfile?>(null) }
    var pendingIncoming by remember { mutableStateOf<CallSession?>(null) }
    var pendingMedia by remember { mutableStateOf("audio") }
    var message by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("ממתין לחיבור...") }
    var busy by remember { mutableStateOf(false) }
    var micOn by remember { mutableStateOf(true) }
    var cameraOn by remember { mutableStateOf(true) }
    var speakerOn by remember { mutableStateOf(true) }
    var remoteReady by remember { mutableStateOf(false) }
    var remoteAnswered by remember { mutableStateOf(false) }
    var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    fun closeCall() {
        engine?.close()
        engine = null
        active = null
        remoteReady = false
        remoteAnswered = false
        localRenderer = null
        remoteRenderer = null
        busy = false
    }

    fun endCall(notifyPeer: Boolean = true) {
        val call = active
        if (call == null) {
            closeCall()
            return
        }
        scope.launch {
            if (notifyPeer) runCatching { repository.sendSignal(call, "hangup") }
            runCatching { repository.setCallStatus(call.id, "ended") }
            closeCall()
        }
    }

    fun createEngine(call: CallSession) {
        engine = WebRtcCallEngine(context, call.mediaType == "video",
            object : WebRtcCallEngine.Listener {
                override fun onLocalDescription(type: String, sdp: String) {
                    scope.launch {
                        runCatching {
                            repository.sendSignal(call, type, buildJsonObject { put("sdp", JsonPrimitive(sdp)) })
                        }.onFailure { message = it.message ?: "שליחת פרטי השיחה נכשלה" }
                    }
                }
                override fun onLocalIceCandidate(candidate: IceCandidate) {
                    scope.launch {
                        runCatching {
                            repository.sendSignal(call, "ice_candidate", buildJsonObject {
                                put("sdpMid", JsonPrimitive(candidate.sdpMid ?: ""))
                                put("sdpMLineIndex", JsonPrimitive(candidate.sdpMLineIndex))
                                put("candidate", JsonPrimitive(candidate.sdp))
                            })
                        }.onFailure { message = it.message ?: "שליחת נתוני החיבור נכשלה" }
                    }
                }
                override fun onConnectionState(state: PeerConnection.IceConnectionState) {
                    status = when (state) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> { remoteAnswered = true; "השיחה מחוברת" }
                        PeerConnection.IceConnectionState.CHECKING -> "יוצר חיבור..."
                        PeerConnection.IceConnectionState.DISCONNECTED -> "החיבור נותק זמנית"
                        PeerConnection.IceConnectionState.FAILED -> "לא הצלחנו לחבר בין המכשירים"
                        PeerConnection.IceConnectionState.CLOSED -> "השיחה הסתיימה"
                        else -> "ממתין לחיבור..."
                    }
                }
                override fun onRemoteVideoTrack(track: VideoTrack) { remoteReady = true }
                override fun onError(error: String) { message = error.take(180) }
            })
    }

    fun startOutgoing(person: PublicProfile, media: String) {
        if (busy || active != null) return
        busy = true
        scope.launch {
            try {
                val id = repository.startCall(person.id, media)
                val session = repository.getCall(id) ?: error("לא ניתן לטעון את פרטי השיחה")
                active = session
                createEngine(session)
                engine?.createOffer()
            } catch (e: Exception) {
                closeCall()
                message = e.message ?: "לא הצלחנו להתחיל את השיחה"
            } finally { busy = false }
        }
    }

    fun accept(call: CallSession) {
        if (busy || active != null) return
        busy = true
        scope.launch {
            try {
                repository.setCallStatus(call.id, "accepted")
                active = call
                createEngine(call)
            } catch (e: Exception) {
                closeCall()
                message = e.message ?: "לא הצלחנו לענות לשיחה"
            } finally { busy = false }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val target = pendingTarget
        val required = if (pendingMedia == "video")
            listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else listOf(Manifest.permission.RECORD_AUDIO)
        val incomingCall = pendingIncoming
        if (required.all { result[it] == true }) {
            if (target != null) startOutgoing(target, pendingMedia)
            else if (incomingCall != null) accept(incomingCall)
        } else if (target != null || incomingCall != null) {
            message = if (pendingMedia == "video")
                "כדי לבצע שיחת וידאו צריך לאשר מיקרופון ומצלמה."
            else "כדי לבצע שיחה קולית צריך לאשר גישה למיקרופון."
        }
        pendingTarget = null
        pendingIncoming = null
    }

    fun requestCall(person: PublicProfile, media: String) {
        pendingTarget = person
        pendingMedia = media
        permissionLauncher.launch(
            if (media == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            else arrayOf(Manifest.permission.RECORD_AUDIO)
        )
    }

    fun requestAccept(call: CallSession) {
        pendingIncoming = call
        pendingTarget = null
        pendingMedia = call.mediaType
        permissionLauncher.launch(
            if (call.mediaType == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            else arrayOf(Manifest.permission.RECORD_AUDIO)
        )
    }

    LaunchedEffect(Unit) {
        runCatching { repository.observeIncomingCalls { incoming = it } }
            .onFailure { message = it.message ?: "בדיקת שיחות נכנסות נכשלה" }
    }


    // Audible call feedback: ringtone for the receiver and ringback for the caller.
    val myUserId = repository.currentUserId().orEmpty()
    DisposableEffect(incoming.isNotEmpty(), active?.id) {
        if (incoming.isNotEmpty() && active == null) CallAudioFeedback.startIncoming(context)
        else CallAudioFeedback.stopIncoming()
        onDispose { CallAudioFeedback.stopIncoming() }
    }
    DisposableEffect(active?.id, active?.callerId, remoteAnswered) {
        val isOutgoingRinging = active != null && active?.callerId == myUserId && !remoteAnswered
        if (isOutgoingRinging) CallAudioFeedback.startOutgoing()
        else CallAudioFeedback.stopOutgoing()
        onDispose { CallAudioFeedback.stopOutgoing() }
    }

    // The callee marks the session accepted; poll its state so the caller stops ringback.
    LaunchedEffect(active?.id, active?.callerId) {
        val call = active ?: return@LaunchedEffect
        if (call.callerId != myUserId) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1200)
            val latest = runCatching { repository.getCall(call.id) }.getOrNull() ?: continue
            when (latest.status) {
                "accepted" -> {
                    remoteAnswered = true
                    status = "הצד השני ענה, מחבר..."
                    break
                }
                "rejected", "busy", "cancelled", "ended", "missed" -> {
                    status = "השיחה לא נענתה"
                    closeCall()
                    break
                }
            }
        }
    }

    val latestCall by rememberUpdatedState(active)
    val latestEngine by rememberUpdatedState(engine)
    DisposableEffect(Unit) {
        onDispose {
            val call = latestCall
            if (call != null) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    runCatching { repository.sendSignal(call, "hangup") }
                    runCatching { repository.setCallStatus(call.id, "ended") }
                }
            }
            latestEngine?.close()
        }
    }

    LaunchedEffect(active?.id, engine) {
        val call = active ?: return@LaunchedEffect
        val media = engine ?: return@LaunchedEffect
        runCatching {
            repository.observeCallSignals(call.id) { signals ->
                signals.forEach { signal ->
                    if (!processedSignalIds.add(signal.id)) return@forEach
                    when (signal.signalType) {
                        "offer" -> {
                            val sdp = signal.payload["sdp"]?.jsonPrimitive?.contentOrNull
                            if (call.calleeId.isNotBlank() && !sdp.isNullOrBlank()) media.acceptOfferAndCreateAnswer(sdp)
                        }
                        "answer" -> {
                            val sdp = signal.payload["sdp"]?.jsonPrimitive?.contentOrNull
                            if (!sdp.isNullOrBlank()) media.applyAnswer(sdp)
                        }
                        "ice_candidate" -> {
                            val candidate = signal.payload["candidate"]?.jsonPrimitive?.contentOrNull
                            val mid = signal.payload["sdpMid"]?.jsonPrimitive?.contentOrNull
                            val line = signal.payload["sdpMLineIndex"]?.jsonPrimitive?.intOrNull ?: 0
                            if (!candidate.isNullOrBlank()) media.addRemoteIceCandidate(mid, line, candidate)
                        }
                        "hangup", "reject", "busy" -> {
                            runCatching { repository.setCallStatus(call.id, "ended") }
                            closeCall()
                        }
                    }
                }
            }
        }.onFailure { message = it.message ?: "החיבור לאותות השיחה נותק" }
    }

    DisposableEffect(engine, localRenderer, active?.mediaType) {
        val current = engine
        val view = localRenderer
        if (current != null && view != null && active?.mediaType == "video") {
            runCatching { current.attachLocalRenderer(view) }
        }
        onDispose { if (current != null && view != null) current.detachLocalRenderer(view) }
    }
    DisposableEffect(engine, remoteReady, remoteRenderer) {
        val current = engine
        val view = remoteRenderer
        var attached = false
        if (current != null && view != null && remoteReady) {
            runCatching { current.attachRemoteRenderer(view) }.onSuccess { attached = true }
        }
        onDispose { if (attached && current != null && view != null) current.detachRemoteRenderer(view) }
    }

    BackHandler(enabled = active != null) { endCall() }

    // Show incoming calls immediately and prominently, not only in the call list.
    val prominentIncomingCall = incoming.firstOrNull()
    if (active == null && prominentIncomingCall != null) {
        val caller = contacts.firstOrNull { it.id == prominentIncomingCall.callerId }
        AlertDialog(
            onDismissRequest = { },
            title = { Text("שיחה נכנסת") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(caller?.displayName ?: "איש קשר מתקשר אליך")
                    Text(if (prominentIncomingCall.mediaType == "video") "שיחת וידאו" else "שיחה קולית")
                }
            },
            confirmButton = {
                IncomingCallSwipeControl(
                    enabled = !busy,
                    onAnswer = { requestAccept(prominentIncomingCall) },
                    onReject = {
                        scope.launch {
                            runCatching { repository.sendSignal(prominentIncomingCall, "reject") }
                            runCatching { repository.setCallStatus(prominentIncomingCall.id, "rejected") }
                            incoming = incoming.filterNot { it.id == prominentIncomingCall.id }
                        }
                    }
                )
            }
        )
    }

    if (active != null) {
        val call = active!!
        val myId = repository.currentUserId().orEmpty()
        val otherId = if (call.callerId == myId) call.calleeId else call.callerId
        val other = contacts.firstOrNull { it.id == otherId }
        Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (call.mediaType == "video") "שיחת וידאו" else "שיחה קולית", style = MaterialTheme.typography.headlineSmall)
            Text(other?.displayName ?: "שיחת Connect", style = MaterialTheme.typography.titleLarge)
            Text(status, color = MaterialTheme.colorScheme.primary)
            if (call.mediaType == "video") {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(factory = { ctx -> SurfaceViewRenderer(ctx).also { remoteRenderer = it } }, modifier = Modifier.fillMaxSize())
                    AndroidView(factory = { ctx -> SurfaceViewRenderer(ctx).also { localRenderer = it } },
                        modifier = Modifier.align(Alignment.BottomEnd).size(118.dp, 160.dp).padding(8.dp))
                }
                OutlinedButton(onClick = { cameraOn = !cameraOn; engine?.setCameraEnabled(cameraOn) }) {
                    Text(if (cameraOn) "כיבוי מצלמה" else "הפעלת מצלמה")
                }
            } else {
                Spacer(Modifier.weight(1f))
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
                        Text("☎", style = MaterialTheme.typography.displayLarge)
                    }
                }
                Spacer(Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { micOn = !micOn; engine?.setMicrophoneEnabled(micOn) }) {
                    Text(if (micOn) "השתקה" else "מיקרופון")
                }
                OutlinedButton(onClick = { speakerOn = !speakerOn; engine?.setSpeakerEnabled(speakerOn) }) {
                    Text(if (speakerOn) "רמקול" else "שמע רגיל")
                }
            }
            Button(
                onClick = { endCall() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text("ניתוק שיחה") }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("שיחות", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onBack) { Text("חזרה") }
            }
            if (initialTarget != null) {
                Text("מתקשרים אל " + initialTarget.displayName)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = { requestCall(initialTarget, "audio") }) { Text("שיחה קולית") }
                    Button(enabled = !busy, onClick = { requestCall(initialTarget, "video") }) { Text("שיחת וידאו") }
                }
            }
            if (incoming.isNotEmpty()) {
                Text("שיחות נכנסות", style = MaterialTheme.typography.titleMedium)
                incoming.forEach { call ->
                    val caller = contacts.firstOrNull { it.id == call.callerId }
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(caller?.displayName ?: "שיחה נכנסת")
                            Text(if (call.mediaType == "video") "שיחת וידאו" else "שיחה קולית")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = !busy, onClick = { requestAccept(call) }) { Text("מענה") }
                                OutlinedButton(enabled = !busy, onClick = {
                                    scope.launch {
                                        runCatching { repository.sendSignal(call, "reject") }
                                        runCatching { repository.setCallStatus(call.id, "rejected") }
                                        incoming = incoming.filterNot { it.id == call.id }
                                    }
                                }) { Text("דחייה") }
                            }
                        }
                    }
                }
            }
            Text("אנשי קשר", style = MaterialTheme.typography.titleMedium)
            if (contacts.isEmpty()) Text("הוסף איש קשר כדי להתחיל שיחה.")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                contacts.forEach { person ->
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(person.displayName.ifBlank { "משתמש Connect" }, style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = !busy, onClick = { requestCall(person, "audio") }) { Text("קולית") }
                                OutlinedButton(enabled = !busy, onClick = { requestCall(person, "video") }) { Text("וידאו") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (busy) AlertDialog(onDismissRequest = { }, title = { Text("מתחבר") },
        text = { Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text("מכין את השיחה...")
        } }, confirmButton = { })
    message?.let { error ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text("הודעה בשיחה") },
            text = { Text(error) }, confirmButton = { TextButton(onClick = { message = null }) { Text("סגירה") } })
    }
}



@Composable
private fun IncomingCallSwipeControl(
    enabled: Boolean,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    var dragOffset by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val knobSize = 58.dp
        val knobPx = with(density) { knobSize.toPx() }
        val maxOffset = ((widthPx - knobPx) / 2f).coerceAtLeast(0f)
        val threshold = maxOffset * 0.62f

        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("← ניתוק", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge)
                    Text("מענה →", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset { androidx.compose.ui.unit.IntOffset(dragOffset.toInt(), 0) }
                        .size(knobSize)
                        .then(
                            if (enabled) Modifier.pointerInput(enabled, maxOffset) {
                                androidx.compose.foundation.gestures.detectDragGestures(
                                    onDragEnd = {
                                        when {
                                            dragOffset >= threshold -> {
                                                dragOffset = 0f
                                                onAnswer()
                                            }
                                            dragOffset <= -threshold -> {
                                                dragOffset = 0f
                                                onReject()
                                            }
                                            else -> dragOffset = 0f
                                        }
                                    },
                                    onDragCancel = { dragOffset = 0f },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset = (dragOffset + amount.x).coerceIn(-maxOffset, maxOffset)
                                    }
                                )
                            } else Modifier
                        ),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = if (dragOffset > 0) MaterialTheme.colorScheme.primary
                        else if (dragOffset < 0) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = 4.dp
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("↔", style = MaterialTheme.typography.headlineSmall,
                            color = if (dragOffset == 0f) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}
