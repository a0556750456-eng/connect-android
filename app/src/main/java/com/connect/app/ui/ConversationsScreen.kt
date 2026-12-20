package com.connect.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.connect.app.data.ChatRepository
import com.connect.app.data.ConversationSummary
import com.connect.app.data.PublicProfile
import kotlinx.coroutines.launch

@Composable
fun ConversationsScreen(
    chatRepository: ChatRepository,
    onOpenConversation: (ConversationSummary) -> Unit,
    onBack: () -> Unit,
    onNewChat: () -> Unit = {},
    contacts: List<PublicProfile> = emptyList(),
    onGroupCreated: (String, String) -> Unit = { _, _ -> },
    initialInviteToken: String? = null,
    onJoinGroupInvite: suspend (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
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
    var conversations by remember { mutableStateOf<List<ConversationSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var searchText by remember { mutableStateOf("") }
    var unreadOnly by remember { mutableStateOf(false) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var groupDescription by remember { mutableStateOf("") }
    var selectedGroupMembers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var creatingGroup by remember { mutableStateOf(false) }
    var groupError by remember { mutableStateOf<String?>(null) }
    var showJoinInvite by remember { mutableStateOf(false) }
    var inviteToken by remember { mutableStateOf("") }
    var joiningInvite by remember { mutableStateOf(false) }
    var joinInviteError by remember { mutableStateOf<String?>(null) }
    val visibleConversations = conversations.filter { conversation ->
        (!unreadOnly || conversation.unreadCount > 0) &&
            (searchText.isBlank() || conversation.displayName.contains(searchText, ignoreCase = true) ||
                conversation.lastMessage.contains(searchText, ignoreCase = true))
    }

    fun refresh() {
        scope.launch {
            loading = true
            try {
                conversations = chatRepository.loadConversations()
                errorText = null
            } catch (error: Exception) {
                errorText = error.message ?: "לא הצלחנו לטעון את השיחות"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(appResumed) { if (appResumed) refresh() }
    LaunchedEffect(initialInviteToken) {
        if (!initialInviteToken.isNullOrBlank()) {
            inviteToken = initialInviteToken
            showJoinInvite = true
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("ההודעות", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("השיחות וההודעות שלך", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onNewChat,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Filled.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("שיחה חדשה", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                    IconButton(onClick = { showCreateGroup = true; groupError = null }) {
                        Icon(Icons.Filled.Forum, contentDescription = "קבוצה חדשה")
                    }
                    TextButton(onClick = { showJoinInvite = true; joinInviteError = null }) {
                        Text("הצטרפות", maxLines = 1)
                    }
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "רענון שיחות")
                    }
                }
            }

            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("חיפוש בשיחות") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchText.isNotBlank()) {
                        IconButton(onClick = { searchText = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "ניקוי החיפוש")
                        }
                    }
                },
                shape = MaterialTheme.shapes.medium
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !unreadOnly, onClick = { unreadOnly = false }, label = { Text("הכול") })
                FilterChip(selected = unreadOnly, onClick = { unreadOnly = true }, label = { Text("לא נקראו") })
            }

            if (loading) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
            } else if (visibleConversations.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        if (conversations.isEmpty()) "עדיין אין שיחות" else "לא נמצאו שיחות מתאימות",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (conversations.isEmpty()) "פתח שיחה דרך אחד מאנשי הקשר שלך."
                        else "נסה לשנות את החיפוש או את מסנן ההודעות.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (searchText.isNotBlank()) TextButton(onClick = { searchText = "" }) { Text("ניקוי החיפוש") }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleConversations, key = { it.conversationId }) { conversation ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenConversation(conversation) },
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.large,
                            tonalElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(48.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            conversation.displayName.trim().firstOrNull()?.toString() ?: "ק",
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            conversation.displayName,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.weight(1f))
                                        conversation.lastMessageAt?.let {
                                            Text(
                                                it.take(16).replace("T", " "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        conversation.lastMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (conversation.unreadCount > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = MaterialTheme.shapes.extraLarge
                                    ) {
                                        Text(
                                            conversation.unreadCount.coerceAtMost(99).toString(),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            errorText?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (showJoinInvite) {
        AlertDialog(
            onDismissRequest = { if (!joiningInvite) showJoinInvite = false },
            title = { Text("הצטרפות לקבוצה") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("הדבק כאן קישור הזמנה או את קוד ההזמנה שקיבלת.")
                    OutlinedTextField(
                        value = inviteToken,
                        onValueChange = {
                            inviteToken = it.trim().take(256)
                            joinInviteError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("קישור או קוד הזמנה") },
                        singleLine = true
                    )
                    joinInviteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (joiningInvite) CircularProgressIndicator()
                }
            },
            confirmButton = {
                TextButton(enabled = !joiningInvite && inviteToken.isNotBlank(), onClick = {
                    val token = inviteToken.trim().substringAfterLast('/').substringBefore('?')
                    scope.launch {
                        joiningInvite = true
                        joinInviteError = null
                        try {
                            onJoinGroupInvite(token)
                            showJoinInvite = false
                            inviteToken = ""
                            refresh()
                        } catch (error: Exception) {
                            joinInviteError = error.message ?: "לא ניתן להצטרף לקבוצה עם הקישור הזה"
                        } finally {
                            joiningInvite = false
                        }
                    }
                }) { Text(if (joiningInvite) "מצטרף..." else "הצטרפות") }
            },
            dismissButton = {
                TextButton(enabled = !joiningInvite, onClick = { showJoinInvite = false }) { Text("ביטול") }
            }
        )
    }

    if (showCreateGroup) {
        AlertDialog(
            onDismissRequest = { if (!creatingGroup) showCreateGroup = false },
            title = { Text("יצירת קבוצה") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(60) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("שם הקבוצה") }
                    )
                    OutlinedTextField(
                        value = groupDescription,
                        onValueChange = { groupDescription = it.take(250) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("תיאור (לא חובה)") }
                    )
                    Text("בחירת משתתפים", fontWeight = FontWeight.SemiBold)
                    if (contacts.isEmpty()) {
                        Text("אין עדיין אנשי קשר שאפשר להוסיף לקבוצה.")
                    } else {
                        contacts.forEach { person ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = person.id in selectedGroupMembers,
                                    onCheckedChange = { checked ->
                                        selectedGroupMembers = if (checked) {
                                            selectedGroupMembers + person.id
                                        } else {
                                            selectedGroupMembers - person.id
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(person.displayName.ifBlank { "משתמש Connect" })
                                    Text(
                                        person.username?.let { "@$it" } ?: "איש קשר",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Text("אפשר לבחור עד 49 אנשי קשר. רק אנשי קשר שמורים ניתנים לצירוף.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    groupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !creatingGroup && groupTitle.isNotBlank() && selectedGroupMembers.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            creatingGroup = true
                            groupError = null
                            try {
                                val id = chatRepository.createGroupConversation(
                                    groupTitle,
                                    groupDescription,
                                    selectedGroupMembers.toList()
                                )
                                val title = groupTitle.trim()
                                showCreateGroup = false
                                groupTitle = ""
                                groupDescription = ""
                                selectedGroupMembers = emptySet()
                                refresh()
                                onGroupCreated(id, title)
                            } catch (error: Exception) {
                                groupError = error.message ?: "לא הצלחנו ליצור את הקבוצה"
                            } finally {
                                creatingGroup = false
                            }
                        }
                    }
                ) { Text(if (creatingGroup) "יוצר קבוצה..." else "יצירת קבוצה") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroup = false }) { Text("ביטול") }
            }
        )
    }
}
