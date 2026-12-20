package com.connect.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.launch

@Composable
fun ConversationsScreen(
    chatRepository: ChatRepository,
    onOpenConversation: (ConversationSummary) -> Unit,
    onBack: () -> Unit,
    onNewChat: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var conversations by remember { mutableStateOf<List<ConversationSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var searchText by remember { mutableStateOf("") }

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

    LaunchedEffect(Unit) { refresh() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ההודעות", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("השיחות וההודעות שלך", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onNewChat) { Text("שיחה חדשה") }
                TextButton(onClick = { refresh() }) { Text("רענון") }
            }

            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("חיפוש בשיחות") }
            )

            if (loading) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
            } else if (conversations.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("עדיין אין שיחות")
                    Text("פתח שיחה דרך אחד מאנשי הקשר שלך.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(conversations.filter { it.displayName.contains(searchText, ignoreCase = true) || it.lastMessage.contains(searchText, ignoreCase = true) }, key = { it.conversationId }) { conversation ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenConversation(conversation) },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(conversation.displayName, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.weight(1f))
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
                                    conversation.lastMessageAt?.let {
                                        Text(it.take(16).replace("T", " "), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Text(
                                    conversation.lastMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            errorText?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
