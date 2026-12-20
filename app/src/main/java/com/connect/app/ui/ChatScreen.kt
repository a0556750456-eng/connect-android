package com.connect.app.ui

import android.Manifest
import android.content.ClipData
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.connect.app.data.ChatMessage
import com.connect.app.data.ChatMessageCache
import com.connect.app.data.ChatMediaCache
import com.connect.app.data.ChatRepository
import com.connect.app.data.GroupMemberSummary
import com.connect.app.data.GroupInviteSummary
import com.connect.app.data.GroupPollSummary
import com.connect.app.data.PeopleRepository
import com.connect.app.data.PublicProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

private enum class ChatMenu { CONVERSATION, ATTACHMENT }

private data class PendingChatAttachment(
    val fileName: String,
    val contentType: String,
    val bytes: ByteArray
)

@Composable
fun ChatScreen(
    conversationId: String,
    title: String,
    chatRepository: ChatRepository,
    onBack: () -> Unit,
    isGroup: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val messageCache = remember(context) { ChatMessageCache(context) }
    val mediaCache = remember(context) { ChatMediaCache(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var appResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> appResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> appResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val listState = rememberLazyListState()
    val refreshMutex = remember(conversationId) { Mutex() }
    val myUserId = remember { runCatching { chatRepository.currentUserId() }.getOrDefault("") }
    var messages by remember(conversationId) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var draft by remember(conversationId) { mutableStateOf("") }
    var draftLoaded by remember(conversationId) { mutableStateOf(false) }
    var loading by remember(conversationId) { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var pendingAttachment by remember(conversationId) { mutableStateOf<PendingChatAttachment?>(null) }
    var activeMenu by remember { mutableStateOf<ChatMenu?>(null) }
    var pendingLocationAction by remember { mutableStateOf("single") }
    var liveLocationJob by remember { mutableStateOf<Job?>(null) }
    var liveLocationMessageId by remember { mutableStateOf<String?>(null) }
    var liveLocationActive by remember { mutableStateOf(false) }
    var showLiveLocationConfirm by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var otherMemberLastReadAt by remember(conversationId) { mutableStateOf<String?>(null) }
    var showConversationDetails by remember { mutableStateOf(false) }
    var showGroupManagement by remember { mutableStateOf(false) }
    var groupMembers by remember { mutableStateOf<List<GroupMemberSummary>>(emptyList()) }
    var groupInvites by remember { mutableStateOf<List<GroupInviteSummary>>(emptyList()) }
    var newGroupInviteLink by remember { mutableStateOf<String?>(null) }
    var groupContacts by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var selectedNewMembers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var groupTitleEdit by remember { mutableStateOf(title) }
    var groupDescriptionEdit by remember { mutableStateOf("") }
    var groupBusy by remember { mutableStateOf(false) }
    var groupError by remember { mutableStateOf<String?>(null) }
    var groupSuccess by remember { mutableStateOf<String?>(null) }
    var groupPolls by remember(conversationId) { mutableStateOf<List<GroupPollSummary>>(emptyList()) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptions by remember { mutableStateOf(listOf("", "")) }
    var pollBusy by remember { mutableStateOf(false) }

    var showWallpaperPicker by remember { mutableStateOf(false) }
    var wallpaperKey by remember(conversationId) {
        mutableStateOf(context.getSharedPreferences("connect_chat_wallpapers", Context.MODE_PRIVATE).getString(conversationId, "default") ?: "default")
    }
    val wallpaperOptions = listOf(
        "default" to ("ברירת מחדל" to MaterialTheme.colorScheme.background),
        "blue" to ("כחול עדין" to Color(0xFFE8F1FF)),
        "green" to ("ירוק עדין" to Color(0xFFEAF5EC)),
        "sand" to ("חול" to Color(0xFFF5EFE4)),
        "dark" to ("כהה" to Color(0xFF20242B))
    )
    val chatBackground = wallpaperOptions.firstOrNull { it.first == wallpaperKey }?.second?.second ?: MaterialTheme.colorScheme.background
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val filteredMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter { it.body.contains(searchQuery.trim(), ignoreCase = true) }
    }

    LaunchedEffect(conversationId) {
        mediaCache.cleanup()
        while (true) {
            delay(6 * 60 * 60 * 1000L)
            mediaCache.cleanup()
        }
    }

    LaunchedEffect(conversationId) {
        draft = context.getSharedPreferences("connect_chat_drafts", Context.MODE_PRIVATE)
            .getString(conversationId, "").orEmpty()
        draftLoaded = true
    }
    LaunchedEffect(conversationId, draft, draftLoaded) {
        if (draftLoaded) {
            context.getSharedPreferences("connect_chat_drafts", Context.MODE_PRIVATE)
                .edit().putString(conversationId, draft).apply()
        }
    }

    fun loadGroupManagement() {
        if (!isGroup) return
        scope.launch {
            groupBusy = true
            groupError = null
            try {
                val details = chatRepository.loadGroupDetails(conversationId)
                groupTitleEdit = details.title
                groupDescriptionEdit = details.description
                val loadedMembers = chatRepository.loadGroupMembers(conversationId)
                groupMembers = loadedMembers
                groupInvites = if (loadedMembers.any { it.userId == myUserId && (it.role == "owner" || it.role == "admin") }) {
                    chatRepository.loadGroupInvites(conversationId)
                } else {
                    emptyList()
                }
                newGroupInviteLink = null
                groupContacts = PeopleRepository().contacts()
                selectedNewMembers = emptySet()
            } catch (error: Exception) {
                groupError = error.message ?: "לא ניתן לטעון את פרטי הקבוצה"
            } finally { groupBusy = false }
        }
    }

    fun refreshMessages(fullSync: Boolean = false, refreshExtras: Boolean = false) {
        scope.launch {
            if (!refreshMutex.tryLock()) return@launch
            try {
                val current = messages
                val newestTimestamp = current.lastOrNull()?.createdAt
                val incoming = if (!fullSync && !newestTimestamp.isNullOrBlank()) {
                    chatRepository.loadMessagesAfter(conversationId, newestTimestamp)
                } else {
                    chatRepository.loadMessages(conversationId)
                }
                val merged = if (fullSync) {
                    incoming
                } else {
                    (current + incoming)
                        .distinctBy { it.id }
                        .sortedBy { it.createdAt }
                        .takeLast(150)
                }
                messages = merged
                if (merged != current) {
                    messageCache.write(myUserId, conversationId, merged)
                }
                if (refreshExtras) {
                    groupPolls = if (isGroup) chatRepository.loadGroupPolls(conversationId) else emptyList()
                    chatRepository.markConversationRead(conversationId)
                    otherMemberLastReadAt = chatRepository.otherMemberLastReadAt(conversationId)
                }
                errorText = null
            } catch (error: Exception) {
                errorText = error.message ?: "לא הצלחנו לטעון את ההודעות"
            } finally {
                refreshMutex.unlock()
                loading = false
            }
        }
    }


    fun beginLiveLocationSharing() {
        if (liveLocationActive) return
        liveLocationJob = scope.launch {
            liveLocationActive = true
            try {
                val firstLocation = getCurrentChatLocation(context)
                    ?: error("לא הצלחנו לקבל מיקום. בדקו שהמיקום במכשיר מופעל.")
                val messageId = chatRepository.sendLocationMessage(
                    conversationId, firstLocation.latitude, firstLocation.longitude, live = true
                ) ?: error("לא ניתן להתחיל שיתוף מיקום")
                liveLocationMessageId = messageId
                refreshMessages(fullSync = true)
                val endAt = System.currentTimeMillis() + 15 * 60 * 1000L
                while (isActive && System.currentTimeMillis() < endAt) {
                    kotlinx.coroutines.delay(15000)
                    if (!isActive) break
                    val location = getCurrentChatLocation(context)
                        ?: error("לא הצלחנו לעדכן את המיקום. השיתוף הופסק.")
                    chatRepository.updateLiveLocationMessage(messageId, location.latitude, location.longitude)
                    refreshMessages(fullSync = true)
                }
                chatRepository.endLiveLocationMessage(messageId)
                liveLocationMessageId = null
                refreshMessages(fullSync = true)
                if (isActive) errorText = "שיתוף המיקום הסתיים לאחר 15 דקות"
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                errorText = error.message ?: "שיתוף המיקום החי נכשל"
                liveLocationMessageId?.let { id ->
                    runCatching { chatRepository.endLiveLocationMessage(id) }
                }
                liveLocationMessageId = null
            } finally {
                liveLocationActive = false
                liveLocationJob = null
                refreshMessages(fullSync = true)
            }
        }
    }

    fun stopLiveLocationSharing() {
        val messageId = liveLocationMessageId
        liveLocationJob?.cancel()
        liveLocationJob = null
        liveLocationActive = false
        liveLocationMessageId = null
        if (messageId != null) {
            scope.launch {
                runCatching { chatRepository.endLiveLocationMessage(messageId) }
                refreshMessages(fullSync = true)
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            if (pendingLocationAction == "live") {
                showLiveLocationConfirm = true
            } else {
                scope.launch {
                    try {
                        val location = getCurrentChatLocation(context)
                            ?: error("לא הצלחנו לקבל מיקום. בדקו שהמיקום במכשיר מופעל.")
                        chatRepository.sendLocationMessage(
                            conversationId, location.latitude, location.longitude, live = false
                        )
                        refreshMessages(fullSync = true)
                        errorText = null
                    } catch (error: Exception) {
                        errorText = error.message ?: "שליחת המיקום נכשלה"
                    }
                }
            }
        } else {
            errorText = "כדי לשתף מיקום צריך לאשר הרשאת מיקום"
        }
    }

    fun requestChatLocation(live: Boolean) {
        pendingLocationAction = if (live) "live" else "single"
        val permissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val hasLocation = permissions.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (hasLocation) {
            if (live) {
                showLiveLocationConfirm = true
            } else {
                scope.launch {
                    try {
                        val location = getCurrentChatLocation(context)
                            ?: error("לא הצלחנו לקבל מיקום. בדקו שהמיקום במכשיר מופעל.")
                        chatRepository.sendLocationMessage(
                            conversationId, location.latitude, location.longitude, live = false
                        )
                        refreshMessages(fullSync = true)
                        errorText = null
                    } catch (error: Exception) {
                        errorText = error.message ?: "שליחת המיקום נכשלה"
                    }
                }
            }
        } else locationPermissionLauncher.launch(permissions)
    }

    fun stageImageFromGallery(uri: Uri) {
        scope.launch {
            uploading = true
            try {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val name = context.contentResolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    ?: "תמונה.jpg"
                val bytes = withContext(Dispatchers.IO) {
                    compressImageForUpload(context, uri)
                }
                pendingAttachment = PendingChatAttachment(
                    name.substringBeforeLast('.', name).take(150) + ".jpg",
                    "image/jpeg",
                    bytes
                )
                errorText = null
            } catch (error: Exception) {
                errorText = error.message ?: "לא הצלחנו לקרוא את התמונה. נסו לבחור אותה שוב."
            } finally {
                uploading = false
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) stageImageFromGallery(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            scope.launch {
                uploading = true
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        ByteArrayOutputStream().use { output ->
                            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)) { "לא ניתן לעבד את התמונה" }
                            output.toByteArray()
                        }
                    }
                    pendingAttachment = PendingChatAttachment(
                        "camera-" + System.currentTimeMillis() + ".jpg",
                        "image/jpeg",
                        bytes
                    )
                    errorText = null
                } catch (error: Exception) {
                    errorText = error.message ?: "שליחת התמונה נכשלה"
                } finally {
                    bitmap.recycle()
                    uploading = false
                }
            }
        }
    }

    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                uploading = true
                try {
                    val name = context.contentResolver.query(
                        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                        ?: "קובץ מצורף"
                    val originalMime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                    val (uploadName, mime, bytes) = withContext(Dispatchers.IO) {
                        if (originalMime.startsWith("image/")) {
                            val compressed = compressImageForUpload(context, uri)
                            Triple(
                                name.substringBeforeLast('.', name).take(150) + ".jpg",
                                "image/jpeg",
                                compressed
                            )
                        } else {
                            val raw = context.contentResolver.openInputStream(uri)?.use {
                                readLimitedBytes(it, 20 * 1024 * 1024)
                            } ?: error("לא ניתן לקרוא את הקובץ")
                            Triple(name, originalMime, raw)
                        }
                    }
                    pendingAttachment = PendingChatAttachment(uploadName, mime, bytes)
                    errorText = null
                } catch (error: Exception) {
                    errorText = error.message ?: "העלאת הקובץ נכשלה"
                } finally {
                    uploading = false
                }
            }
        }
    }

    LaunchedEffect(appResumed) {
        if (!appResumed && liveLocationActive) {
            stopLiveLocationSharing()
        }
    }

    LaunchedEffect(conversationId, appResumed) {
        if (!appResumed) return@LaunchedEffect
        val cachedMessages = messageCache.read(myUserId, conversationId)
        if (cachedMessages.isNotEmpty()) {
            messages = cachedMessages
            loading = false
        }
        refreshMessages(fullSync = cachedMessages.isEmpty(), refreshExtras = true)
        try {
            chatRepository.observeNewMessages(conversationId) {
                // Realtime events fetch only rows at or newer than the last cached message.
                refreshMessages(refreshExtras = true)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            errorText = error.message ?: "החיבור לעדכונים בזמן אמת נותק"
        }
    }

    // Realtime is the primary delivery path. A slower full refresh is retained
    // as a recovery path for missed events, edits and live-location updates.
    LaunchedEffect(conversationId, appResumed) {
        if (!appResumed) return@LaunchedEffect
        while (true) {
            delay(if (messages.any { it.messageType == "live_location" }) 10_000L else 30_000L)
            refreshMessages(fullSync = true, refreshExtras = true)
        }
    }

    LaunchedEffect(conversationId, appResumed, isGroup) {
        if (!appResumed || !isGroup) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            runCatching { chatRepository.loadGroupPolls(conversationId) }
                .onSuccess { groupPolls = it }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    if (showLiveLocationConfirm) {
        AlertDialog(
            onDismissRequest = { showLiveLocationConfirm = false },
            title = { Text("שיתוף מיקום בזמן אמת") },
            text = {
                Text("המיקום שלך ישותף עם המשתתף בשיחה למשך עד 15 דקות, כל עוד השיחה פתוחה. אפשר לעצור בכל רגע. אם תצא מהשיחה או תעבור לאפליקציה אחרת, השיתוף ייעצר.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showLiveLocationConfirm = false
                    beginLiveLocationSharing()
                }) { Text("התחלת שיתוף") }
            },
            dismissButton = {
                TextButton(onClick = { showLiveLocationConfirm = false }) { Text("ביטול") }
            }
        )
    }

    if (showWallpaperPicker) {
        AlertDialog(
            onDismissRequest = { showWallpaperPicker = false },
            title = { Text("טפט לשיחה") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    wallpaperOptions.forEach { (key, option) ->
                        TextButton(onClick = {
                            wallpaperKey = key
                            context.getSharedPreferences("connect_chat_wallpapers", Context.MODE_PRIVATE)
                                .edit().putString(conversationId, key).apply()
                            showWallpaperPicker = false
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(color = option.second, shape = RoundedCornerShape(8.dp), modifier = Modifier.padding(2.dp)) {
                                    Spacer(Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                                }
                                Text(option.first)
                                if (wallpaperKey == key) Text("✓")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWallpaperPicker = false }) { Text("סגירה") } }
        )
    }

    if (showCreatePollDialog && isGroup) {
        AlertDialog(
            onDismissRequest = { if (!pollBusy) showCreatePollDialog = false },
            title = { Text("יצירת סקר קבוצתי") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pollQuestion,
                        onValueChange = { pollQuestion = it.take(180) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("שאלת הסקר") },
                        singleLine = false,
                        maxLines = 3
                    )
                    pollOptions.forEachIndexed { index, option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = option,
                                onValueChange = { value ->
                                    pollOptions = pollOptions.toMutableList().also { it[index] = value.take(60) }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text("אפשרות ${index + 1}") },
                                singleLine = true
                            )
                            if (pollOptions.size > 2) {
                                TextButton(onClick = {
                                    pollOptions = pollOptions.filterIndexed { i, _ -> i != index }
                                }) { Text("הסרה") }
                            }
                        }
                    }
                    if (pollOptions.size < 8) {
                        TextButton(onClick = { pollOptions = pollOptions + "" }) { Text("＋ הוספת אפשרות") }
                    }
                    Text("אפשר לבחור אפשרות אחת. ניתן לשנות הצבעה כל עוד הסקר פתוח.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (pollBusy) CircularProgressIndicator()
                }
            },
            confirmButton = {
                Button(
                    enabled = !pollBusy && pollQuestion.isNotBlank() &&
                        pollOptions.size in 2..8 && pollOptions.all { it.isNotBlank() },
                    onClick = {
                        scope.launch {
                            pollBusy = true
                            try {
                                chatRepository.createGroupPoll(conversationId, pollQuestion, pollOptions)
                                pollQuestion = ""
                                pollOptions = listOf("", "")
                                showCreatePollDialog = false
                                refreshMessages(fullSync = true, refreshExtras = true)
                            } catch (error: Exception) {
                                errorText = error.message ?: "יצירת הסקר נכשלה"
                            } finally { pollBusy = false }
                        }
                    }
                ) { Text("פרסום סקר") }
            },
            dismissButton = {
                TextButton(enabled = !pollBusy, onClick = { showCreatePollDialog = false }) { Text("ביטול") }
            }
        )
    }

    if (showGroupManagement && isGroup) {
        AlertDialog(
            onDismissRequest = { if (!groupBusy) showGroupManagement = false },
            title = { Text("ניהול קבוצה") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val myGroupRole = groupMembers.firstOrNull { it.userId == myUserId }?.role
                    val canManageGroup = myGroupRole == "owner" || myGroupRole == "admin"
                    if (canManageGroup) {
                    OutlinedTextField(value = groupTitleEdit, onValueChange = { groupTitleEdit = it.take(60) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("שם הקבוצה") }, singleLine = true)
                    OutlinedTextField(value = groupDescriptionEdit, onValueChange = { groupDescriptionEdit = it.take(250) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("תיאור הקבוצה") }, minLines = 2, maxLines = 3)
                    TextButton(enabled = !groupBusy, onClick = {
                        scope.launch {
                            groupBusy = true
                            groupError = null
                            try {
                                chatRepository.updateGroupDetails(conversationId, groupTitleEdit, groupDescriptionEdit)
                                groupSuccess = "פרטי הקבוצה נשמרו"
                            } catch (error: Exception) {
                                groupError = error.message ?: "שמירת פרטי הקבוצה נכשלה"
                            } finally { groupBusy = false }
                        }
                    }) { Text("שמירת פרטים") }
                    }

                    if (canManageGroup) {
                        Text("קישורי הזמנה", fontWeight = FontWeight.SemiBold)
                        Text("אפשר ליצור קישור זמני. הקישור מכיל קוד חד־פעמי שאינו נשמר כטקסט בשרת.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(enabled = !groupBusy, onClick = {
                            scope.launch {
                                groupBusy = true
                                groupError = null
                                try {
                                    val invite = chatRepository.createGroupInvite(conversationId)
                                    newGroupInviteLink = "connect://group-invite/${invite.token}"
                                    groupInvites = chatRepository.loadGroupInvites(conversationId)
                                    groupSuccess = "קישור הזמנה נוצר: תוקף 7 ימים ועד 20 הצטרפויות"
                                } catch (error: Exception) {
                                    groupError = error.message ?: "יצירת קישור ההזמנה נכשלה"
                                } finally { groupBusy = false }
                            }
                        }) { Text("יצירת קישור הזמנה") }

                        newGroupInviteLink?.let { inviteLink ->
                            Text("הקישור החדש מוכן לשיתוף. שמור או שתף אותו עכשיו; הקוד המלא לא יוצג שוב.", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("קישור לקבוצת Connect", inviteLink))
                                    Toast.makeText(context, "קישור ההזמנה הועתק", Toast.LENGTH_SHORT).show()
                                }) { Text("העתקה") }
                                TextButton(onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, inviteLink)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "שיתוף קישור לקבוצה"))
                                }) { Text("שיתוף") }
                            }
                        }

                        groupInvites.forEach { invite ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${invite.usesCount}/${invite.maxUses} הצטרפויות", style = MaterialTheme.typography.bodyMedium)
                                    Text("בתוקף עד ${invite.expiresAt.take(16).replace("T", " ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(enabled = !groupBusy, onClick = {
                                    scope.launch {
                                        groupBusy = true
                                        try {
                                            chatRepository.revokeGroupInvite(invite.id)
                                            groupInvites = chatRepository.loadGroupInvites(conversationId)
                                            groupSuccess = "קישור ההזמנה בוטל"
                                        } catch (error: Exception) {
                                            groupError = error.message ?: "ביטול הקישור נכשל"
                                        } finally { groupBusy = false }
                                    }
                                }) { Text("ביטול") }
                            }
                        }
                    }

                    Text("משתתפים (${groupMembers.size}/50)", fontWeight = FontWeight.SemiBold)
                    groupMembers.forEach { member ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.displayName, fontWeight = FontWeight.Medium)
                                Text(when (member.role) {
                                    "owner" -> "בעלים"
                                    "admin" -> "מנהל"
                                    else -> "משתתף"
                                }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (member.userId == myUserId && member.role != "owner") {
                                TextButton(enabled = !groupBusy, onClick = {
                                    scope.launch {
                                        groupBusy = true
                                        try {
                                            chatRepository.removeGroupMember(conversationId, myUserId)
                                            showGroupManagement = false
                                            onBack()
                                        } catch (error: Exception) {
                                            groupError = error.message ?: "לא ניתן לצאת מהקבוצה"
                                        } finally { groupBusy = false }
                                    }
                                }) { Text("יציאה") }
                            } else if (member.userId != myUserId && member.role != "owner" &&
                                (myGroupRole == "owner" || (myGroupRole == "admin" && member.role == "member"))) {
                                TextButton(enabled = !groupBusy, onClick = {
                                    scope.launch {
                                        groupBusy = true
                                        try {
                                            chatRepository.removeGroupMember(conversationId, member.userId)
                                            groupMembers = chatRepository.loadGroupMembers(conversationId)
                                        } catch (error: Exception) {
                                            groupError = error.message ?: "הסרת המשתתף נכשלה"
                                        } finally { groupBusy = false }
                                    }
                                }) { Text("הסרה") }
                            }
                            if (groupMembers.any { it.userId == myUserId && it.role == "owner" } &&
                                member.userId != myUserId && member.role != "owner") {
                                TextButton(enabled = !groupBusy, onClick = {
                                    scope.launch {
                                        groupBusy = true
                                        try {
                                            chatRepository.setGroupMemberRole(conversationId, member.userId,
                                                if (member.role == "admin") "member" else "admin")
                                            groupMembers = chatRepository.loadGroupMembers(conversationId)
                                        } catch (error: Exception) {
                                            groupError = error.message ?: "עדכון התפקיד נכשל"
                                        } finally { groupBusy = false }
                                    }
                                }) { Text(if (member.role == "admin") "הסר מנהל" else "מנהל") }
                            }
                        }
                    }
                    val currentMemberIds = groupMembers.map { it.userId }.toSet()
                    val addableContacts = groupContacts.filter { it.id !in currentMemberIds }
                    if (canManageGroup && addableContacts.isNotEmpty()) {
                        Text("הוספת אנשי קשר", fontWeight = FontWeight.SemiBold)
                        addableContacts.forEach { person ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = person.id in selectedNewMembers, onCheckedChange = { checked ->
                                    selectedNewMembers = if (checked) selectedNewMembers + person.id else selectedNewMembers - person.id
                                })
                                Text(person.displayName.ifBlank { "משתמש Connect" })
                            }
                        }
                        Button(enabled = !groupBusy && selectedNewMembers.isNotEmpty() &&
                            groupMembers.size + selectedNewMembers.size <= 50, onClick = {
                            scope.launch {
                                groupBusy = true
                                groupError = null
                                try {
                                    chatRepository.addGroupMembers(conversationId, selectedNewMembers.toList())
                                    groupSuccess = "המשתתפים נוספו לקבוצה"
                                    loadGroupManagement()
                                } catch (error: Exception) {
                                    groupError = error.message ?: "הוספת המשתתפים נכשלה"
                                    groupBusy = false
                                }
                            }
                        }) { Text("הוספה לקבוצה") }
                    }
                    groupSuccess?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    groupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (groupBusy) CircularProgressIndicator()
                }
            },
            confirmButton = { TextButton(onClick = { showGroupManagement = false }) { Text("סגירה") } }
        )
    }

    if (showConversationDetails) {
        AlertDialog(
            onDismissRequest = { showConversationDetails = false },
            title = { Text("פרטי שיחה") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    Text(if (isGroup) "קבוצה" else "שיחה אישית")
                    Text(messages.size.toString() + " הודעות נטענו במכשיר")
                    Text("ההודעות מתעדכנות בזמן אמת כאשר החיבור זמין.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showConversationDetails = false }) { Text("סגירה") }
            }
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = chatBackground) {
        Column(
            modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "חזרה") }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(if (isGroup) "קבוצה" else "שיחה אישית", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    IconButton(onClick = { activeMenu = if (activeMenu == ChatMenu.CONVERSATION) null else ChatMenu.CONVERSATION }) { Icon(Icons.Filled.MoreVert, contentDescription = "אפשרויות שיחה") }
                    DropdownMenu(expanded = activeMenu == ChatMenu.CONVERSATION, onDismissRequest = { activeMenu = null }) {
                        DropdownMenuItem(text = { Text("חיפוש בהודעות") }, onClick = { activeMenu = null; searchOpen = !searchOpen; searchQuery = "" })
                        DropdownMenuItem(text = { Text("שינוי טפט") }, onClick = { activeMenu = null; showWallpaperPicker = true })
                        DropdownMenuItem(text = { Text("פרטי שיחה") }, onClick = { activeMenu = null; showConversationDetails = true })
                        if (isGroup) {
                            DropdownMenuItem(text = { Text("ניהול קבוצה") }, onClick = {
                                activeMenu = null
                                showGroupManagement = true
                                loadGroupManagement()
                            })
                            DropdownMenuItem(text = { Text("יצירת סקר") }, onClick = {
                                activeMenu = null
                                pollQuestion = ""
                                pollOptions = listOf("", "")
                                showCreatePollDialog = true
                            })
                        }
                        DropdownMenuItem(text = { Text("רענון הודעות") }, onClick = { activeMenu = null; refreshMessages(fullSync = true, refreshExtras = true) })
                    }
                }
            }

            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(120) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("חיפוש בהודעות...") }
                )
                if (searchQuery.isNotBlank()) {
                    Text("נמצאו ${filteredMessages.size} תוצאות", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            when {
                loading -> Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
                messages.isEmpty() -> Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("זאת תחילת השיחה")
                    Text("שלח הודעה כדי להתחיל לדבר.", style = MaterialTheme.typography.bodySmall)
                }
                else -> if (filteredMessages.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(if (searchQuery.isBlank()) "אין הודעות להצגה" else "לא נמצאו הודעות מתאימות")
                    }
                } else LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredMessages, key = { it.id }) { message ->
                        val mine = message.senderId == myUserId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End
                        ) {
                            Surface(
                                color = if (mine) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (mine) 5.dp else 18.dp,
                                    bottomEnd = if (mine) 18.dp else 5.dp
                                )
                            ) {
                                Column(Modifier.heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 9.dp)) {
                                    if (message.messageType == "poll") {
                                        val poll = groupPolls.firstOrNull { it.messageId == message.id }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Filled.Poll, contentDescription = null, tint = MaterialTheme.colorScheme.primary); Text("סקר קבוצתי", fontWeight = FontWeight.SemiBold) }
                                        Text(message.body, fontWeight = FontWeight.Medium)
                                        if (poll != null) {
                                            poll.options.forEachIndexed { index, option ->
                                                val count = poll.voteCounts.getOrElse(index) { 0 }
                                                val selected = poll.myOptionIndex == index
                                                TextButton(
                                                    enabled = !poll.isClosed,
                                                    onClick = {
                                                        scope.launch {
                                                            try {
                                                                chatRepository.castGroupPollVote(message.id, index)
                                                                groupPolls = chatRepository.loadGroupPolls(conversationId)
                                                                errorText = null
                                                            } catch (error: Exception) {
                                                                errorText = error.message ?: "ההצבעה נכשלה"
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Text((if (selected) "✓ " else "") + option + "  ·  " + count)
                                                }
                                            }
                                            Text(
                                                "סה״כ הצבעות: ${poll.voteCounts.sum()}" +
                                                    if (poll.isClosed) " · הסקר נסגר" else " · ניתן לשנות הצבעה",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!poll.isClosed && poll.createdBy == myUserId) {
                                                TextButton(onClick = {
                                                    scope.launch {
                                                        try {
                                                            chatRepository.closeGroupPoll(message.id)
                                                            groupPolls = chatRepository.loadGroupPolls(conversationId)
                                                        } catch (error: Exception) {
                                                            errorText = error.message ?: "סגירת הסקר נכשלה"
                                                        }
                                                    }
                                                }) { Text("סגירת סקר") }
                                            }
                                        } else {
                                            Text("טוען אפשרויות סקר...")
                                        }
                                    } else if (message.messageType == "location" || message.messageType == "live_location" || message.messageType == "live_location_ended") {
                                        val coordinates = message.body.split(",")
                                        val lat = coordinates.getOrNull(0)?.toDoubleOrNull()
                                        val lon = coordinates.getOrNull(1)?.toDoubleOrNull()
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary); Text(when (message.messageType) { "live_location" -> "מיקום בזמן אמת"; "live_location_ended" -> "שיתוף המיקום הסתיים"; else -> "מיקום משותף" }) }
                                        if (lat != null && lon != null) {
                                            TextButton(onClick = {
                                                val mapUri = Uri.parse("geo:$lat,$lon?q=$lat,$lon")
                                                context.startActivity(Intent(Intent.ACTION_VIEW, mapUri))
                                            }) { Text("פתיחה במפה") }
                                        } else Text("נתוני המיקום אינם תקינים")
                                    } else if (message.mediaPath != null) {
                                        if (message.messageType == "image") {
                                            var imageFile by remember(message.id) { mutableStateOf<File?>(null) }
                                            var imageLoading by remember(message.id) { mutableStateOf(true) }
                                            LaunchedEffect(message.id, message.mediaPath) {
                                                imageLoading = true
                                                imageFile = runCatching {
                                                    mediaCache.getImageFile(chatRepository, message.mediaPath, message.createdAt)
                                                }.getOrNull()
                                                imageLoading = false
                                            }
                                            if (imageFile != null) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(imageFile)
                                                        .memoryCacheKey("chat-image:${message.mediaPath}")
                                                        .diskCachePolicy(CachePolicy.DISABLED)
                                                        .build(),
                                                    contentDescription = message.body.ifBlank { "תמונה שנשלחה" },
                                                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                                                    contentScale = ContentScale.Fit
                                                )
                                            } else {
                                                Text(if (imageLoading) "טוען תמונה..." else "לא ניתן לטעון את התמונה")
                                            }
                                        }
                                        Text(
                                            (if (message.messageType == "image") "תמונה: " else "קובץ: ") + message.body,
                                            color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = {
                                            scope.launch {
                                                try {
                                                    val url = chatRepository.createAttachmentUrl(message.mediaPath)
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                } catch (error: Exception) {
                                                    errorText = error.message ?: "לא ניתן לפתוח את הקובץ"
                                                }
                                            }
                                        }) { Text(if (message.messageType == "image") "פתיחת תמונה" else "פתיחת קובץ") }
                                    } else {
                                        Text(message.body, color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Start,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Connect message", message.body))
                                            Toast.makeText(context, "ההודעה הועתקה", Toast.LENGTH_SHORT).show()
                                        }) { Text("העתקה") }
                                        TextButton(onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, message.body)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "שיתוף הודעה"))
                                        }) { Text("שיתוף") }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            message.createdAt.take(16).replace("T", " "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (mine && messages.lastOrNull { it.senderId == myUserId }?.id == message.id) {
                                            Text(
                                                if (otherMemberLastReadAt != null &&
                                                    runCatching {
                                                        java.time.Instant.parse(otherMemberLastReadAt) >= java.time.Instant.parse(message.createdAt)
                                                    }.getOrDefault(false)
                                                ) " · נקרא" else " · נשלח",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            errorText?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            pendingAttachment?.let { attachment ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (attachment.contentType.startsWith("image/")) "תמונה מוכנה לשליחה" else "קובץ מוכן לשליחה",
                                fontWeight = FontWeight.SemiBold)
                            Text(attachment.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        TextButton(enabled = !sending && !uploading, onClick = { pendingAttachment = null }) {
                            Text("הסרה")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    TextButton(
                        enabled = !uploading && !sending,
                        onClick = { activeMenu = if (activeMenu == ChatMenu.ATTACHMENT) null else ChatMenu.ATTACHMENT }
                    ) { Text("＋") }
                    DropdownMenu(
                        expanded = activeMenu == ChatMenu.ATTACHMENT,
                        onDismissRequest = { activeMenu = null }
                    ) {
                        DropdownMenuItem(
                            text = { Text("בחירת תמונה") },
                            onClick = {
                                activeMenu = null
                                imagePicker.launch("image/*")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("צילום תמונה") },
                            onClick = {
                                activeMenu = null
                                cameraLauncher.launch(null)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("צירוף קובץ") },
                            onClick = {
                                activeMenu = null
                                attachmentPicker.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("שליחת מיקום") },
                            onClick = {
                                activeMenu = null
                                requestChatLocation(false)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (liveLocationActive) "עצירת מיקום בזמן אמת" else "שיתוף מיקום בזמן אמת") },
                            onClick = {
                                activeMenu = null
                                if (liveLocationActive) stopLiveLocationSharing()
                                else requestChatLocation(true)
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(4000) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("הודעה...") },
                    maxLines = 4,
                    enabled = !sending && !uploading
                )
                Button(
                    enabled = (draft.isNotBlank() || pendingAttachment != null) && !sending && !uploading,
                    onClick = {
                        val text = draft.trim()
                        val attachment = pendingAttachment
                        scope.launch {
                            sending = true
                            try {
                                if (attachment != null) {
                                    uploading = true
                                    chatRepository.uploadAttachment(
                                        conversationId,
                                        attachment.fileName,
                                        attachment.contentType,
                                        attachment.bytes
                                    )
                                    pendingAttachment = null
                                    uploading = false
                                }
                                if (text.isNotBlank()) {
                                    chatRepository.sendTextMessage(conversationId, text)
                                    draft = ""
                                }
                                refreshMessages(fullSync = true)
                                errorText = null
                            } catch (error: Exception) {
                                errorText = error.message ?: "השליחה נכשלה"
                            } finally {
                                uploading = false
                                sending = false
                            }
                        }
                    }
                ) {
                    if (sending || uploading) CircularProgressIndicator()
                    else {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("שליחה", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}



private fun compressImageForUpload(context: Context, uri: Uri): ByteArray {
    val resolver = context.contentResolver
    val sourceBytes = resolver.openInputStream(uri)?.use {
        readLimitedBytes(it, 20 * 1024 * 1024)
    } ?: error("אין גישה לקובץ התמונה שנבחר. נסו לבחור אותה שוב.")
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) {
        "פורמט התמונה אינו נתמך או שהקובץ פגום"
    }

    val maxDimension = 1920
    var sampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > maxDimension * 2) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    var bitmap = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, options)
        ?: error("לא ניתן לפענח את התמונה. נסו קובץ JPG או PNG.")

    try {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest > maxDimension) {
            val scale = maxDimension.toFloat() / largest.toFloat()
            val resized = Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (resized !== bitmap) {
                bitmap.recycle()
                bitmap = resized
            }
        }
        return ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)) {
                "לא ניתן לדחוס את התמונה"
            }
            output.toByteArray()
        }
    } finally {
        bitmap.recycle()
    }
}

private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray {
    val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        require(count <= maxBytes - total) { "גודל הקובץ המרבי הוא 20MB" }
        total += count
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}


private suspend fun getCurrentChatLocation(context: Context): Location? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null

    return withTimeoutOrNull(20000) {
        suspendCancellableCoroutine { continuation ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (continuation.isActive) continuation.resume(location)
                    runCatching { manager.removeUpdates(this) }
                }
            }
            continuation.invokeOnCancellation {
                runCatching { manager.removeUpdates(listener) }
            }
            try {
                val providers = manager.getProviders(true).filter { provider ->
                    if (fine) {
                        provider == LocationManager.GPS_PROVIDER || provider == LocationManager.NETWORK_PROVIDER
                    } else {
                        provider == LocationManager.NETWORK_PROVIDER
                    }
                }
                if (providers.isEmpty()) {
                    if (continuation.isActive) continuation.resume(null)
                } else {
                    providers.forEach { provider ->
                        manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    }
                }
            } catch (error: SecurityException) {
                runCatching { manager.removeUpdates(listener) }
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }
}
