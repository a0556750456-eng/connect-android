package com.connect.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.NotificationManager
import android.os.Build
import android.provider.Settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Scaffold
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.connect.app.data.PeopleRepository
import com.connect.app.PushTokenSync
import com.connect.app.MainActivity
import com.connect.app.data.AuthRepository
import com.connect.app.data.ChatRepository
import com.connect.app.data.CallRepository
import com.connect.app.data.PublicProfile
import com.connect.app.data.ConversationSummary
import com.connect.app.update.AppUpdate
import com.connect.app.update.UpdateManager
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream

@Composable
fun PeopleScreen(onDarkThemeChange: (Boolean) -> Unit, onSignOut: () -> Unit) {
    val repository = remember { PeopleRepository() }
    val authRepository = remember { AuthRepository() }
    val chatRepository = remember { ChatRepository() }
    val callRepository = remember { CallRepository() }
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
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<PublicProfile?>(null) }
    var contacts by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var results by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var savingProfile by remember { mutableStateOf(false) }
    var activeConversationId by remember { mutableStateOf<String?>(null) }
    var activeConversationKind by remember { mutableStateOf("direct") }
    var activeChatPerson by remember { mutableStateOf<PublicProfile?>(null) }
    var selectedContact by remember { mutableStateOf<PublicProfile?>(null) }
    var callTarget by remember { mutableStateOf<PublicProfile?>(null) }
    var pendingIncomingCallId by remember { mutableStateOf<String?>(null) }
    var openingChat by remember { mutableStateOf(false) }
    var showConversations by remember { mutableStateOf(true) }
    var showProfile by remember { mutableStateOf(false) }
    var showUpdates by remember { mutableStateOf(false) }
    var showCalls by remember { mutableStateOf(false) }
    val showCallsState by rememberUpdatedState(showCalls)
    var settingsCategory by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var installingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0) }
    var downloadedBytes by remember { mutableStateOf(0L) }
    var totalDownloadBytes by remember { mutableStateOf(0L) }
    var availableUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var showAccountSettings by remember { mutableStateOf(true) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }
    var accountBusy by remember { mutableStateOf(false) }
    var accountMessage by remember { mutableStateOf<String?>(null) }
    var accountMessageIsError by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteConfirmation by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var phoneBusy by remember { mutableStateOf(false) }
    var phoneMessage by remember { mutableStateOf<String?>(null) }
    var phoneMessageIsError by remember { mutableStateOf(false) }
    var avatarBusy by remember { mutableStateOf(false) }
    var avatarMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                avatarBusy = true
                avatarMessage = null
                try {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use {
                        readLimitedBytes(it, 5 * 1024 * 1024)
                    } ?: error("לא ניתן לקרוא את התמונה")
                    repository.uploadMyAvatar(bytes, mime)
                    profile = repository.myProfile()
                    avatarMessage = "תמונת הפרופיל עודכנה"
                } catch (error: Exception) {
                    avatarMessage = error.message ?: "לא הצלחנו לעדכן תמונה"
                } finally {
                    avatarBusy = false
                }
            }
        }
    }

    fun refresh() {
        scope.launch {
            busy = true
            try {
                profile = repository.myProfile()
                phoneNumber = repository.myContactPhone().orEmpty()
                profile?.let {
                    displayName = it.displayName
                    username = it.username.orEmpty()
                    bio = it.bio
                }
                contacts = repository.contacts()
                message = null
            } catch (error: Exception) {
                message = error.message ?: "לא הצלחנו לטעון את הפרופיל ואנשי הקשר"
            } finally {
                busy = false
            }
        }
    }

    BackHandler(enabled = showProfile && settingsCategory != null) {
        settingsCategory = null
    }

    BackHandler(enabled = selectedContact != null) {
        selectedContact = null
    }

    BackHandler(enabled = activeConversationId != null) {
        activeConversationId = null
        activeChatPerson = null
    }

    LaunchedEffect((activity as? com.connect.app.MainActivity)?.pendingGroupInviteToken) {
        if (!(activity as? com.connect.app.MainActivity)?.pendingGroupInviteToken.isNullOrBlank()) {
            showConversations = true
            showProfile = false
            showUpdates = false
            showCalls = false
            selectedContact = null
            activeConversationId = null
            callTarget = null
        }
    }

    LaunchedEffect(Unit) { refresh() }

    // FCM token registration is lightweight and runs only when the app is visible.
    LaunchedEffect(appResumed) {
        if (appResumed) PushTokenSync.sync(context)
    }

    val pendingPushIntent = (activity as? MainActivity)?.pendingPushIntent
    LaunchedEffect(pendingPushIntent) {
        if (pendingPushIntent != null) {
            when (pendingPushIntent.getStringExtra("push_type")) {
                "message" -> {
                    val conversationId = pendingPushIntent.getStringExtra("conversation_id")
                    if (!conversationId.isNullOrBlank()) {
                        activeChatPerson = PublicProfile(id = "", displayName = "שיחה")
                        activeConversationKind = "direct"
                        activeConversationId = conversationId
                        selectedContact = null
                        showCalls = false
                        showConversations = false
                        showProfile = false
                        showUpdates = false
                    }
                }
                "call" -> {
                    pendingIncomingCallId = pendingPushIntent.getStringExtra("call_id")
                    callTarget = null
                    activeConversationId = null
                    selectedContact = null
                    showCalls = true
                    showConversations = false
                    showProfile = false
                    showUpdates = false
                }
            }
            (activity as? MainActivity)?.consumePushIntent()
        }
    }

    // Keep call signaling connected only while the app is visible.
    // This releases the realtime socket in the background to reduce battery use.
    LaunchedEffect(appResumed, showCallsState) {
        if (!appResumed || showCallsState) return@LaunchedEffect
        try {
            callRepository.observeIncomingCalls { calls ->
                if (calls.isNotEmpty() && !showCallsState) {
                    selectedContact = null
                    activeConversationId = null
                    callTarget = null
                    showCalls = true
                    showConversations = false
                    showProfile = false
                    showUpdates = false
                }
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            message = error.message ?: "לא ניתן להאזין לשיחות נכנסות"
        }
    }

    activeConversationId?.let { conversationId ->
        ChatScreen(
            conversationId = conversationId,
            title = activeChatPerson?.displayName?.ifBlank { "שיחה" } ?: "שיחה",
            chatRepository = chatRepository,
            onBack = { activeConversationId = null; activeChatPerson = null; activeConversationKind = "direct" },
            isGroup = activeConversationKind == "group"
        )
        return
    }

    selectedContact?.let { person ->
        ContactDetailsScreen(
            person = person,
            avatarUrl = repository.avatarUrl(person.avatarPath),
            onBack = { selectedContact = null },
            onMessage = {
                scope.launch {
                    try {
                        val conversationId = chatRepository.openOrCreateDirectConversation(person.id)
                        activeChatPerson = person
                        activeConversationKind = "direct"
                        selectedContact = null
                        activeConversationId = conversationId
                    } catch (error: Exception) {
                        message = error.message ?: "לא הצלחנו לפתוח שיחה"
                        selectedContact = null
                    }
                }
            },
            onAudioCall = {
                callTarget = person
                selectedContact = null
                showCalls = true
                showConversations = false
                showProfile = false
                showUpdates = false
            },
            onVideoCall = {
                callTarget = person
                selectedContact = null
                showCalls = true
                showConversations = false
                showProfile = false
                showUpdates = false
            },
            onRemoveContact = {
                scope.launch {
                    try {
                        repository.removeContact(person.id)
                        contacts = repository.contacts()
                        selectedContact = null
                        message = "איש הקשר הוסר מהרשימה שלך"
                    } catch (error: Exception) {
                        message = error.message ?: "לא ניתן להסיר את איש הקשר"
                    }
                }
            }
        )
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NavigationBarItem(
                    selected = showConversations,
                    onClick = { showConversations = true; showProfile = false; showUpdates = false; showCalls = false },
                    icon = { Icon(Icons.Filled.ChatBubble, contentDescription = "הודעות") },
                    label = { Text("הודעות") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = !showConversations && !showProfile && !showUpdates && !showCalls,
                    onClick = { showConversations = false; showProfile = false; showUpdates = false; showCalls = false },
                    icon = { Icon(Icons.Filled.Groups, contentDescription = "אנשי קשר") },
                    label = { Text("אנשי קשר") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = showUpdates,
                    onClick = { showConversations = false; showProfile = false; showUpdates = true; showCalls = false },
                    icon = { Icon(Icons.Filled.DynamicFeed, contentDescription = "עדכונים") },
                    label = { Text("עדכונים") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = showCalls,
                    onClick = { showConversations = false; showProfile = false; showUpdates = false; showCalls = true },
                    icon = { Icon(Icons.Filled.Call, contentDescription = "שיחות") },
                    label = { Text("שיחות") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = showProfile,
                    onClick = { showConversations = false; showProfile = true; showUpdates = false; showCalls = false; settingsCategory = null },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "הגדרות") },
                    label = { Text("הגדרות") },
                    colors = itemColors
                )
            }
        }
    ) { innerPadding ->
        if (showUpdates) {
            StatusScreen(
                contacts = contacts,
                modifier = Modifier.padding(innerPadding)
            )
        } else if (showProfile && settingsCategory == "notifications") {
            NotificationSettingsScreen(
                modifier = Modifier.padding(innerPadding),
                onBack = { settingsCategory = null }
            )
        } else if (showProfile && settingsCategory == "appearance") {
            AppearanceSettingsScreen(
                onBack = { settingsCategory = null },
                onDarkThemeChange = onDarkThemeChange
            )
        } else if (showProfile && settingsCategory == "privacy") {
            PermissionSettingsScreen(
                modifier = Modifier.padding(innerPadding),
                onBack = { settingsCategory = null }
            )
        } else if (showProfile && settingsCategory == "updates") {
            Surface(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TextButton(onClick = { settingsCategory = null }) {
                        Text("חזרה להגדרות")
                    }
                    Text("מרכז העדכונים", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "כאן בודקים, מורידים ומתקינים עדכונים רשמיים של Connect.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("הגרסה המותקנת", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "לא ידוע",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                checkingUpdate = true
                                updateMessage = null
                                availableUpdate = null
                                try {
                                    availableUpdate = UpdateManager.checkForUpdate(
                                        activity ?: throw IllegalStateException("לא ניתן לפתוח את מרכז העדכונים")
                                    )
                                    updateMessage = if (availableUpdate == null) "האפליקציה מעודכנת לגרסה האחרונה" else "נמצא עדכון חדש"
                                } catch (error: Exception) {
                                    updateMessage = error.message ?: "בדיקת העדכונים נכשלה"
                                } finally {
                                    checkingUpdate = false
                                }
                            }
                        },
                        enabled = !checkingUpdate && !installingUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (checkingUpdate) CircularProgressIndicator()
                        else Text("בדיקת עדכונים")
                    }
                    availableUpdate?.let { update ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("גרסה חדשה זמינה: ${update.version}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                if (update.notes.isNotBlank()) Text(update.notes.take(1200))
                                Button(
                                    enabled = !installingUpdate && !checkingUpdate && activity != null,
                                    onClick = {
                                        scope.launch {
                                            installingUpdate = true
                                            updateMessage = null
                                            try {
                                                downloadProgress = 0
                                                downloadedBytes = 0L
                                                totalDownloadBytes = 0L
                                                UpdateManager.downloadAndInstall(
                                                    activity ?: throw IllegalStateException("לא ניתן לפתוח את מתקין העדכונים"),
                                                    update.apkUrl
                                                ) { percent, downloaded, total ->
                                                    downloadProgress = percent
                                                    downloadedBytes = downloaded
                                                    totalDownloadBytes = total
                                                }
                                            } catch (error: Exception) {
                                                updateMessage = error.message ?: "התקנת העדכון נכשלה"
                                            } finally {
                                                installingUpdate = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (installingUpdate) CircularProgressIndicator()
                                    else Text("הורדה והתקנה")
                                }
                                if (installingUpdate) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgress / 100f },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text("הורדה: $downloadProgress%  (${formatDownloadSize(downloadedBytes)} מתוך ${formatDownloadSize(totalDownloadBytes)})")
                                }
                            }
                        }
                    }
                    updateMessage?.let { status ->
                        Text(
                            status,
                            color = if (status.contains("מעודכנת")) MaterialTheme.colorScheme.primary
                                else if (status.contains("נמצא עדכון")) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        } else if (showProfile && settingsCategory != null && settingsCategory !in listOf("profile", "account")) {
            PlaceholderSectionScreen(
                title = when (settingsCategory) {
                    "privacy" -> "פרטיות והרשאות"
                    "calls" -> "שיחות קול ווידאו"
                    "notifications" -> "התראות וצלילים"
                    "storage" -> "אחסון ונתונים"
                    "appearance" -> "מראה ושפה"
                    "devices" -> "מכשירים מקושרים"
                    "chats" -> "הודעות וצ׳אטים"
                    "contacts" -> "אנשי קשר"
                    "accessibility" -> "נגישות"
                    "updates" -> "עדכוני אפליקציה"
                    "about" -> "אודות Connect"
                    "help" -> "עזרה ותמיכה"
                    else -> "הגדרות"
                },
                subtitle = "זהו מבנה ההגדרות הראשוני. אפשרויות שעדיין דורשות פיתוח מסומנות במפורש ולא מוצגות כפעילות.",
                sections = when (settingsCategory) {
                    "privacy" -> listOf("נראות הפרופיל — בתכנון", "ניהול משתמשים חסומים — בתכנון", "הרשאות האפליקציה", "פרטיות מספר הטלפון")
                    "calls" -> listOf("העדפות שיחות קול ווידאו", "מיקרופון ומצלמה", "שיחה ברקע — בתכנון", "היסטוריית שיחות")
                    "notifications" -> listOf("התראות הודעות", "צלילי הודעות", "התראות שיחות", "רטט והצגה במסך נעילה")
                    "storage" -> listOf("נפח אחסון בשימוש", "תמונות וקבצים שהתקבלו — בתכנון", "שימוש בנתונים סלולריים — בתכנון", "ניקוי מטמון — בתכנון")
                    "appearance" -> listOf("ערכת נושא בהירה וכהה", "שפת האפליקציה: עברית / אנגלית", "גודל טקסט — בתכנון")
                    "devices" -> listOf("רשימת מכשירים מקושרים — בתכנון", "קישור מכשיר חדש — בתכנון", "ניתוק מכשיר — בתכנון")
                    "chats" -> listOf("תצוגת שיחה", "אישור קריאה — בתכנון", "הודעות שמורות — בתכנון", "ניהול מדיה וקבצים — בתכנון")
                    "contacts" -> listOf("חיפוש משתמשים", "אנשי קשר שמורים", "הוספה והסרה של איש קשר", "סנכרון אנשי קשר — בתכנון")
                    "accessibility" -> listOf("גודל טקסט — בתכנון", "ניגודיות — בתכנון", "תמיכה בקורא מסך — בתכנון")
                    "updates" -> listOf("בדיקת עדכונים", "גרסה מותקנת", "היסטוריית שינויים — בתכנון")
                    "about" -> listOf("Connect — אפליקציית תקשורת", "פרטי גרסה", "מדיניות פרטיות — בתכנון", "תנאי שימוש — בתכנון")
                    "help" -> listOf("שאלות נפוצות — בתכנון", "דיווח על תקלה", "יצירת קשר עם התמיכה — בתכנון")
                    else -> listOf("הגדרות כלליות", "אפשרויות נוספות — בתכנון")
                },
                modifier = Modifier.padding(innerPadding),
                onBack = { settingsCategory = null }
            )
        } else if (showCalls) {
            CallsScreen(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contacts = contacts,
                initialTarget = callTarget,
                initialCallId = pendingIncomingCallId,
                visible = true,
                onBack = {
                    callTarget = null
                    pendingIncomingCallId = null
                    showCalls = false
                    showConversations = false
                    showProfile = false
                    showUpdates = false
                }
            )
        } else if (showConversations) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ConversationsScreen(
                chatRepository = chatRepository,
                contacts = contacts,
                onGroupCreated = { id, title ->
                    activeChatPerson = PublicProfile(id = "", displayName = title)
                    activeConversationKind = "group"
                    activeConversationId = id
                },
                initialInviteToken = (activity as? com.connect.app.MainActivity)?.pendingGroupInviteToken,
                onJoinGroupInvite = { token ->
                    val groupId = chatRepository.joinGroupByInvite(token)
                    val details = chatRepository.loadGroupDetails(groupId)
                    activeChatPerson = PublicProfile(id = "", displayName = details.title.ifBlank { "קבוצה" })
                    activeConversationKind = "group"
                    activeConversationId = groupId
                    showConversations = false
                    showProfile = false
                    showUpdates = false
                    showCalls = false
                    (activity as? com.connect.app.MainActivity)?.consumeGroupInviteIntent()
                },
                onOpenConversation = { conversation ->
                    activeChatPerson = PublicProfile(
                        id = "",
                        displayName = conversation.displayName,
                        username = conversation.username
                    )
                    activeConversationKind = conversation.kind
                    activeConversationId = conversation.conversationId
                },
                onBack = { },
                onNewChat = { showConversations = false; showProfile = false; showUpdates = false; showCalls = false }
            )
            }
        } else {
    Surface(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(if (showProfile) (settingsCategory ?: "הגדרות") else "אנשי קשר", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (showProfile) {
                    TextButton(onClick = onSignOut) { Text("התנתקות") }
                }
            }

            if (showProfile) {
            if (settingsCategory == null) {
                SettingsHomeScreen(onSelect = { settingsCategory = it })
            } else {
            if (settingsCategory == "profile") {
            profile?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AsyncImage(
                            model = repository.avatarUrl(it.avatarPath),
                            contentDescription = "תמונת פרופיל",
                            modifier = Modifier.size(72.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                        Column {
                            Text(it.displayName.ifBlank { "הפרופיל שלי" }, fontWeight = FontWeight.SemiBold)
                            Text(it.username?.let { name -> "@$name" } ?: "עדיין לא הוגדר שם משתמש")
                            if (it.bio.isNotBlank()) Text(it.bio)
                        }
                    }
                }
            }
            }

            if (settingsCategory == "account" && showAccountSettings) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("אבטחת החשבון", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("החלפת סיסמה")
                        OutlinedTextField(
                            value = currentPassword,
                            onValueChange = { currentPassword = it; accountMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text("סיסמה נוכחית") }
                        )
                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it; accountMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text("סיסמה חדשה (לפחות 8 תווים)") }
                        )
                        OutlinedTextField(
                            value = confirmNewPassword,
                            onValueChange = { confirmNewPassword = it; accountMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text("אימות סיסמה חדשה") }
                        )
                        Button(
                            enabled = !accountBusy && currentPassword.isNotBlank() &&
                                newPassword.length >= 8 && newPassword == confirmNewPassword,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    accountBusy = true
                                    accountMessage = null
                                    try {
                                        authRepository.changePassword(currentPassword, newPassword)
                                        currentPassword = ""
                                        newPassword = ""
                                        confirmNewPassword = ""
                                        accountMessage = "הסיסמה עודכנה בהצלחה"
                                        accountMessageIsError = false
                                    } catch (error: Exception) {
                                        accountMessage = error.message ?: "לא הצלחנו לעדכן את הסיסמה"
                                        accountMessageIsError = true
                                    } finally {
                                        accountBusy = false
                                    }
                                }
                            }
                        ) {
                            if (accountBusy) CircularProgressIndicator()
                            else Text("עדכון סיסמה")
                        }
                        accountMessage?.let {
                            Text(it, color = if (accountMessageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        }
                        Text("מחיקת חשבון", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("המחיקה מסירה את החשבון ואת הנתונים האישיים המשויכים אליו. לא ניתן לבטל אותה.")
                        TextButton(
                            enabled = !accountBusy,
                            onClick = {
                                deletePassword = ""
                                deleteConfirmation = ""
                                showDeleteDialog = true
                            }
                        ) { Text("מחיקת החשבון", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            if (settingsCategory == "account" && showDeleteDialog) {
                AlertDialog(
                    onDismissRequest = { if (!accountBusy) showDeleteDialog = false },
                    title = { Text("מחיקת חשבון לצמיתות") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("הפעולה תמחק את החשבון, הפרופיל, אנשי הקשר, הודעות שנשלחו והיסטוריית השיחות. אי אפשר לשחזר את הנתונים לאחר המחיקה.")
                            OutlinedTextField(
                                value = deletePassword,
                                onValueChange = { deletePassword = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                label = { Text("הסיסמה הנוכחית") }
                            )
                            OutlinedTextField(
                                value = deleteConfirmation,
                                onValueChange = { deleteConfirmation = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("כתוב מחק כדי לאשר") }
                            )
                            Text("אפשר לאמת באמצעות הסיסמה הנוכחית או להתחבר מחדש עם Google.")
                            TextButton(
                                enabled = !accountBusy,
                                onClick = {
                                    scope.launch {
                                        accountBusy = true
                                        accountMessage = null
                                        try {
                                            authRepository.signInWithGoogle()
                                            accountMessage = "נפתח אימות Google. לאחר החזרה לאפליקציה אפשר להמשיך במחיקה."
                                            accountMessageIsError = false
                                        } catch (error: Exception) {
                                            accountMessage = error.message ?: "אימות Google נכשל"
                                            accountMessageIsError = true
                                        } finally {
                                            accountBusy = false
                                        }
                                    }
                                }
                            ) { Text("אימות מחדש עם Google") }
                            accountMessage?.let {
                                Text(it, color = if (accountMessageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !accountBusy && deleteConfirmation == "מחק",
                            onClick = {
                                scope.launch {
                                    accountBusy = true
                                    accountMessage = null
                                    try {
                                        authRepository.deleteAccount(deletePassword)
                                        showDeleteDialog = false
                                        onSignOut()
                                    } catch (error: Exception) {
                                        accountMessage = error.message ?: "מחיקת החשבון נכשלה"
                                        accountMessageIsError = true
                                    } finally {
                                        accountBusy = false
                                    }
                                }
                            }
                        ) { Text(if (accountBusy) "מוחק..." else "מחיקה לצמיתות", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(enabled = !accountBusy, onClick = { showDeleteDialog = false }) { Text("ביטול") }
                    }
                )
            }

            if (settingsCategory == "profile") {
            Text("תמונת פרופיל", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    model = profile?.avatarPath?.let { repository.avatarUrl(it) },
                    contentDescription = "תמונת פרופיל",
                    modifier = Modifier.size(64.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Button(onClick = { avatarPicker.launch("image/*") }, enabled = !avatarBusy) {
                        Text(if (avatarBusy) "מעלה תמונה..." else "בחירת תמונה")
                    }
                    avatarMessage?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
                }
            }
            Text("עריכת הפרופיל", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("שם לתצוגה") }
            )
            OutlinedTextField(
                value = username,
                onValueChange = { value -> username = value.filter { ch -> ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_' }.lowercase() },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("שם משתמש") },
                placeholder = { Text("3–24 תווים באנגלית, מספרים או _") }
            )
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                supportingText = { Text("${bio.length}/160") },
                label = { Text("אודות") }
            )
            Button(
                onClick = {
                    scope.launch {
                        savingProfile = true
                        try {
                            repository.updateMyProfile(displayName, username, bio)
                            profile = repository.myProfile()
                            message = "הפרופיל נשמר בהצלחה"
                        } catch (error: Exception) {
                            message = if (error.message.orEmpty().contains("duplicate", true)) {
                                "שם המשתמש כבר תפוס. בחר שם אחר."
                            } else error.message ?: "לא הצלחנו לשמור את הפרופיל"
                        } finally {
                            savingProfile = false
                        }
                    }
                },
                enabled = !savingProfile,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (savingProfile) CircularProgressIndicator()
                else Text("שמירת פרופיל")
            }

            Text("מספר טלפון (לא מאומת)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("אפשר לשמור מספר טלפון בפרטי החשבון בלי SMS. המספר פרטי ולא יוצג בפרופיל הציבורי; עד לאימות לא ניתן יהיה למצוא אותך באמצעותו.")
            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it; phoneMessage = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("מספר טלפון") },
                placeholder = { Text("05XXXXXXXX או +972...") }
            )
            Button(
                onClick = {
                    scope.launch {
                        phoneBusy = true
                        phoneMessage = null
                        try {
                            repository.saveContactPhone(phoneNumber)
                            phoneMessage = "מספר הטלפון נשמר בחשבון. לא נשלח SMS."
                            phoneMessageIsError = false
                        } catch (error: Exception) {
                            phoneMessage = error.message ?: "שמירת מספר הטלפון נכשלה"
                            phoneMessageIsError = true
                        } finally {
                            phoneBusy = false
                        }
                    }
                },
                enabled = !phoneBusy && phoneNumber.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (phoneBusy) "שומר..." else "שמירת מספר טלפון") }
            phoneMessage?.let {
                Text(it, color = if (phoneMessageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            } // profile settings section
            } // settings category selected
            
            }
            if (!showProfile) {
            Text("חיפוש משתמשים", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; results = emptyList(); message = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("שם, שם משתמש או מספר טלפון") },
                placeholder = { Text("חפש שם או הזן מספר טלפון מדויק") }
            )
            Button(
                onClick = {
                    scope.launch {
                        searching = true
                        try {
                            results = repository.searchPeople(search)
                            message = if (results.isEmpty()) "לא נמצאו משתמשים מתאימים" else null
                        } catch (error: Exception) {
                            message = error.message ?: "החיפוש נכשל"
                        } finally {
                            searching = false
                        }
                    }
                },
                enabled = search.trim().length >= 2 && !searching,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (searching) CircularProgressIndicator()
                else Text("חיפוש")
            }

            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (results.isNotEmpty()) {
                Text("תוצאות חיפוש", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    results.forEach { person ->
                        PersonRow(person = person, actionLabel = "הוספה") {
                            scope.launch {
                                try {
                                    repository.addContact(person.id)
                                    contacts = repository.contacts()
                                    results = results.filterNot { it.id == person.id }
                                    message = "איש הקשר נוסף"
                                } catch (error: Exception) {
                                    message = error.message ?: "לא הצלחנו להוסיף איש קשר"
                                }
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("אנשי קשר", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${contacts.size}", color = MaterialTheme.colorScheme.secondary)
            }
            when {
                busy -> CircularProgressIndicator()
                contacts.isEmpty() -> Text("עדיין אין אנשי קשר. חפש משתמש והוסף אותו לרשימה.")
                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    contacts.forEach { person ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = repository.avatarUrl(person.avatarPath),
                                        contentDescription = "תמונת פרופיל",
                                        modifier = Modifier.size(52.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            person.displayName.ifBlank { "משתמש Connect" },
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            person.username?.let { "@$it" } ?: "ללא שם משתמש",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    TextButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = { selectedContact = person }
                                    ) { Text("פרטים") }
                                    TextButton(
                                        modifier = Modifier.weight(1f),
                                        enabled = !openingChat,
                                        onClick = {
                                            scope.launch {
                                                openingChat = true
                                                try {
                                                    activeChatPerson = person
                                                    activeConversationId = chatRepository.openOrCreateDirectConversation(person.id)
                                                    message = null
                                                } catch (error: Exception) {
                                                    activeChatPerson = null
                                                    message = error.message ?: "לא הצלחנו לפתוח שיחה"
                                                } finally {
                                                    openingChat = false
                                                }
                                            }
                                        }
                                    ) { Text("שיחה") }
                                    TextButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            scope.launch {
                                                try {
                                                    repository.removeContact(person.id)
                                                    contacts = contacts.filterNot { it.id == person.id }
                                                } catch (error: Exception) {
                                                    message = error.message ?: "לא הצלחנו להסיר איש קשר"
                                                }
                                            }
                                        }
                                    ) { Text("הסרה", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
        }
    }
}

@Composable
private fun PersonRow(person: PublicProfile, actionLabel: String, onAction: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(person.displayName.ifBlank { "משתמש Connect" }, fontWeight = FontWeight.SemiBold)
                Text(person.username?.let { "@$it" } ?: "ללא שם משתמש", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun formatDownloadSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.US, "%.1f MB", mb)
}

private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray {
    val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        require(count <= maxBytes - total) {
            if (maxBytes <= 5 * 1024 * 1024) "התמונה חייבת להיות עד 5MB" else "הקובץ גדול מדי"
        }
        total += count
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}


@Composable
private fun NotificationSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("חזרה") }
            Text("התראות", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            "ניהול ההתראות מתבצע דרך הגדרות Android, כדי שהבחירות יישמרו גם כשהאפליקציה סגורה.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("כל ההתראות", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("הפעלה או חסימה של התראות Connect במכשיר.")
                Button(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("פתיחת הגדרות ההתראות") }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("התראות הודעות", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("בחירת צליל, רטט והצגה עבור הודעות חדשות.")
                TextButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            putExtra(Settings.EXTRA_CHANNEL_ID, "connect_messages")
                        }
                        context.startActivity(intent)
                    }
                ) { Text("הגדרות התראות הודעות") }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("התראות שיחות", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("בחירת צליל, רטט והצגה עבור שיחות נכנסות.")
                TextButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            putExtra(Settings.EXTRA_CHANNEL_ID, "connect_calls")
                        }
                        context.startActivity(intent)
                    }
                ) { Text("הגדרות התראות שיחות") }
            }
        }
    }
}

@Composable
private fun PermissionSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refresh by remember { mutableStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val notificationPermissionGranted = remember(refresh) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val notificationsEnabled = remember(refresh) {
        notificationPermissionGranted && notificationManager.areNotificationsEnabled()
    }
    val microphoneGranted = remember(refresh) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val cameraGranted = remember(refresh) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val fullScreenAllowed = remember(refresh) {
        Build.VERSION.SDK_INT < 34 || notificationManager.canUseFullScreenIntent()
    }
    val installAllowed = remember(refresh) { context.packageManager.canRequestPackageInstalls() }

    val requiredRuntimePermissions = buildList {
        if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionGranted) add(Manifest.permission.POST_NOTIFICATIONS)
        if (!microphoneGranted) add(Manifest.permission.RECORD_AUDIO)
        if (!cameraGranted) add(Manifest.permission.CAMERA)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh++ }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("חזרה") }
            Text("פרטיות והרשאות", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            "כאן אפשר לבדוק אילו הרשאות Connect קיבלה. מצלמה ומיקרופון נדרשים לשיחות; התראות נדרשות לקבלת הודעות ושיחות כשהאפליקציה ברקע. אפשר לאשר רק את מה שנוח לך.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("הרשאות בזמן שימוש", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                PermissionStatusRow("התראות", "קבלת הודעות ועדכוני שיחות", notificationsEnabled)
                PermissionStatusRow("מיקרופון", "שיחות קול ווידאו", microphoneGranted)
                PermissionStatusRow("מצלמה", "שיחות וידאו וצילום מתוך האפליקציה", cameraGranted)

                Button(
                    onClick = {
                        if (requiredRuntimePermissions.isNotEmpty()) {
                            permissionLauncher.launch(requiredRuntimePermissions.toTypedArray())
                        }
                    },
                    enabled = requiredRuntimePermissions.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (requiredRuntimePermissions.isEmpty()) "הרשאות בזמן שימוש אושרו" else "בקשת ההרשאות החסרות")
                }
                TextButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        })
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("ניהול הגדרות התראות") }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("הרשאות מיוחדות", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                PermissionStatusRow("הצגה במסך נעילה", "הצגת מסך שיחה נכנסת מעל מסך הנעילה", fullScreenAllowed)
                if (Build.VERSION.SDK_INT >= 34 && !fullScreenAllowed) {
                    TextButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                data = android.net.Uri.parse("package:" + context.packageName)
                            })
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("אישור התראות מסך מלא") }
                }
                PermissionStatusRow("התקנת עדכונים", "מאפשר ל-Connect לפתוח התקנת APK מתוך מרכז העדכונים", installAllowed)
                if (!installAllowed) {
                    TextButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                                data = android.net.Uri.parse("package:" + context.packageName)
                            })
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("אישור התקנת עדכונים") }
                }
                Text("פעילות ברקע", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("כדי לצמצם עיכובים בהתראות ובשיחות, בדוק שהמכשיר לא מגביל את Connect בחיסכון בסוללה.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("פתיחת הגדרות חיסכון בסוללה") }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("הרשאות שלא נדרשות כרגע", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("מיקום, יומן שיחות, SMS ואנשי קשר במכשיר אינם בשימוש בגרסה הנוכחית, ולכן Connect לא תבקש אותם. אנשי הקשר בתוך Connect מנוהלים בחשבון האפליקציה ואינם דורשים גישה לספר הטלפונים.")
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(title: String, description: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (granted) "מאושר" else "לא מאושר",
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium
        )
    }
}
