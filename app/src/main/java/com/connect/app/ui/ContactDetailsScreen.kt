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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    onVideoCall: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("חזרה לאנשי קשר") }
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
            Text("שליחת הודעה")
        }
        Button(onClick = onAudioCall, modifier = Modifier.fillMaxWidth()) {
            Text("שיחה קולית")
        }
        Button(onClick = onVideoCall, modifier = Modifier.fillMaxWidth()) {
            Text("שיחת וידאו")
        }
    }
}
