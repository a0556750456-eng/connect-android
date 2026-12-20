package com.connect.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.connect.app.data.PublicProfile

@Composable
fun ContactDetailsScreen(
    person: PublicProfile,
    avatarUrl: String?,
    onBack: () -> Unit,
    onMessage: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onRemoveContact: () -> Unit
) {
    var showRemoveDialog by remember { mutableStateOf(false) }
    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text("הסרת איש קשר") },
            text = { Text("להסיר את ${person.displayName.ifBlank { "איש הקשר" }} מרשימת אנשי הקשר שלך? השיחות וההודעות הקיימות לא יימחקו.") },
            confirmButton = {
                TextButton(onClick = { showRemoveDialog = false; onRemoveContact() }) { Text("הסר איש קשר") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false }) { Text("ביטול") }
            }
        )
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = null); Text("אנשי קשר", modifier = Modifier.padding(start = 4.dp)) }
            Spacer(Modifier.weight(1f))
            Text("פרטי איש קשר", style = MaterialTheme.typography.titleMedium)
        }
        AsyncImage(
            model = avatarUrl,
            contentDescription = "תמונת פרופיל",
            modifier = Modifier.size(112.dp).clip(CircleShape),
            contentScale = ContentScale.Crop
        )
        Text(
            person.displayName.ifBlank { "משתמש Connect" },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            person.username?.let { "@$it" } ?: "ללא שם משתמש",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (person.bio.isNotBlank()) {
            Text(person.bio, style = MaterialTheme.typography.bodyLarge)
        }
        Button(onClick = onMessage, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.ChatBubble, contentDescription = null)
            Text("שליחת הודעה", modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(onClick = onAudioCall, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Call, contentDescription = null)
            Text("שיחה קולית", modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(onClick = onVideoCall, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Videocam, contentDescription = null)
            Text("שיחת וידאו", modifier = Modifier.padding(start = 8.dp))
        }
        TextButton(onClick = { showRemoveDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text("הסרת איש קשר", color = MaterialTheme.colorScheme.error)
        }
    }
}
