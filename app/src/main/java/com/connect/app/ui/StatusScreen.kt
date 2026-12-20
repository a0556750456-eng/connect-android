package com.connect.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.connect.app.data.PublicProfile
import com.connect.app.data.StatusItem
import com.connect.app.data.StatusRepository
import com.connect.app.data.StatusUpdate
import kotlinx.coroutines.launch
import java.io.InputStream

@Composable
fun StatusScreen(
    contacts: List<PublicProfile>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { StatusRepository() }
    val scope = rememberCoroutineScope()
    var statuses by remember { mutableStateOf<List<StatusItem>>(emptyList()) }
    var caption by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var selectedStatus by remember { mutableStateOf<StatusItem?>(null) }
    var forwardingStatus by remember { mutableStateOf<StatusUpdate?>(null) }
    var showComposer by remember { mutableStateOf(false) }
    var audienceMode by remember { mutableStateOf("contacts") }
    var selectedAudienceIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun resetAudience() {
        audienceMode = "contacts"
        selectedAudienceIds = emptySet()
    }

    fun refresh() {
        scope.launch {
            loading = true
            errorText = null
            try {
                statuses = repository.loadStatuses()
            } catch (error: Exception) {
                errorText = error.message ?: "לא ניתן לטעון סטטוסים"
            } finally {
                loading = false
            }
        }
    }

    fun publishMedia(uri: Uri) {
        scope.launch {
            busy = true
            errorText = null
            try {
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = context.contentResolver.openInputStream(uri)?.use {
                    readStatusBytes(it, 50 * 1024 * 1024)
                } ?: error("לא ניתן לקרוא את הקובץ")
                val name = uri.lastPathSegment ?: if (mime.startsWith("video/")) "video.mp4" else "image.jpg"
                repository.createMediaStatus(
                    name, mime, bytes, caption, audienceMode, selectedAudienceIds.toList()
                )
                caption = ""
                resetAudience()
                refresh()
            } catch (error: Exception) {
                errorText = error.message ?: "לא הצלחנו לפרסם את המדיה"
            } finally {
                busy = false
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) publishMedia(uri)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) publishMedia(uri)
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("עדכונים", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            TextButton(onClick = { refresh() }, enabled = !loading) { Text("רענון") }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("הסטטוס שלך", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("שתף משהו חדש עם אנשי הקשר", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { showComposer = true }, enabled = !busy) {
                    Text("הוספת עדכון")
                }
            }
        }

        errorText?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (busy || loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) { CircularProgressIndicator(modifier = Modifier.size(22.dp)) }
        }

        Text("עדכונים אחרונים", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (!loading && statuses.isEmpty()) {
            Text("עדיין אין סטטוסים. אפשר לפרסם את הראשון שלך.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            statuses.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        selectedStatus = item
                        scope.launch { runCatching { repository.markViewed(item.update.id) } }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (item.mediaUrl != null && item.update.mediaType == "image") {
                            AsyncImage(
                                model = item.mediaUrl,
                                contentDescription = "תצוגה מקדימה של סטטוס",
                                modifier = Modifier.size(54.dp).clip(CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Surface(
                                modifier = Modifier.size(54.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(
                                        if (item.update.mediaType == "video") Icons.Filled.Videocam else Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                item.author?.displayName?.ifBlank { "משתמש Connect" } ?: "משתמש Connect",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                item.update.textContent.ifBlank {
                                    if (item.update.mediaType == "video") "סרטון" else if (item.update.mediaType == "image") "תמונה" else "סטטוס"
                                },
                                maxLines = 1,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (item.viewedByMe) "נצפה" else "חדש",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text("פתיחה", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (showComposer) {
        AlertDialog(
            onDismissRequest = { if (!busy) showComposer = false },
            title = { Text("פרסום סטטוס") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it.take(700) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("מה חדש?") },
                        supportingText = { Text("${caption.length}/700") },
                        minLines = 2,
                        maxLines = 4
                    )
                    Text("מי יוכל לצפות בסטטוס?", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = audienceMode == "contacts", onClick = {
                            audienceMode = "contacts"
                            selectedAudienceIds = emptySet()
                        })
                        Text("כל אנשי הקשר")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = audienceMode == "contacts_except", onClick = {
                            audienceMode = "contacts_except"
                            selectedAudienceIds = emptySet()
                        })
                        Text("כל אנשי הקשר למעט נבחרים")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = audienceMode == "selected", onClick = {
                            audienceMode = "selected"
                            selectedAudienceIds = emptySet()
                        })
                        Text("רק אנשי קשר נבחרים")
                    }
                    if (audienceMode != "contacts") {
                        if (contacts.isEmpty()) {
                            Text("אין אנשי קשר זמינים לבחירה.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            contacts.forEach { person ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = person.id in selectedAudienceIds,
                                        onCheckedChange = { checked ->
                                            selectedAudienceIds = if (checked) {
                                                selectedAudienceIds + person.id
                                            } else {
                                                selectedAudienceIds - person.id
                                            }
                                        }
                                    )
                                    Text(person.displayName.ifBlank { "משתמש Connect" })
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showComposer = false; imagePicker.launch("image/*") },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) { Text("תמונה") }
                        OutlinedButton(
                            onClick = { showComposer = false; videoPicker.launch("video/*") },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) { Text("סרטון") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && caption.isNotBlank() &&
                        (audienceMode != "selected" || selectedAudienceIds.isNotEmpty()),
                    onClick = {
                        scope.launch {
                            busy = true
                            errorText = null
                            try {
                                repository.createTextStatus(caption, audienceMode, selectedAudienceIds.toList())
                                caption = ""
                                resetAudience()
                                showComposer = false
                                refresh()
                            } catch (error: Exception) {
                                errorText = error.message ?: "לא הצלחנו לפרסם סטטוס"
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) { Text("פרסום") }
            },
            dismissButton = {
                TextButton(onClick = { showComposer = false }) { Text("ביטול") }
            }
        )
    }

    selectedStatus?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedStatus = null },
            title = { Text(item.author?.displayName ?: "סטטוס") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.update.mediaType == "image" && item.mediaUrl != null) {
                        AsyncImage(
                            model = item.mediaUrl,
                            contentDescription = "תמונה בסטטוס",
                            modifier = Modifier.fillMaxWidth().height(280.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else if (item.update.mediaType == "video" && item.mediaUrl != null) {
                        Button(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(item.mediaUrl), "video/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            })
                        }) { Text("הפעלת הסרטון") }
                    }
                    if (item.update.textContent.isNotBlank()) Text(item.update.textContent)
                    Text("תוקף עד: ${item.update.expiresAt}", style = MaterialTheme.typography.labelSmall)
                    if (item.update.authorId == repository.currentUserId()) {
                        Text("צפיות: ${item.viewerCount}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingStatus = item.update; selectedStatus = null }) {
                    Text("העברה לאיש קשר")
                }
            },
            dismissButton = {
                Row {
                    if (item.update.authorId == repository.currentUserId()) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { repository.deleteStatus(item.update) }
                                    .onFailure { errorText = it.message ?: "לא ניתן למחוק את הסטטוס" }
                                selectedStatus = null
                                refresh()
                            }
                        }) { Text("מחיקה") }
                    }
                    TextButton(onClick = { selectedStatus = null }) { Text("סגירה") }
                }
            }
        )
    }

    forwardingStatus?.let { status ->
        AlertDialog(
            onDismissRequest = { forwardingStatus = null },
            title = { Text("העברת סטטוס") },
            text = {
                if (contacts.isEmpty()) {
                    Text("אין אנשי קשר להעביר אליהם כרגע.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        contacts.forEach { contact ->
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorText = null
                                        try {
                                            repository.forwardStatus(status, contact.id)
                                            forwardingStatus = null
                                            refresh()
                                        } catch (error: Exception) {
                                            errorText = error.message ?: "לא הצלחנו להעביר את הסטטוס"
                                            forwardingStatus = null
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(contact.displayName.ifBlank { contact.username ?: "איש קשר" }) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingStatus = null }) { Text("ביטול") }
            }
        )
    }
}

private fun readStatusBytes(input: InputStream, maxBytes: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        require(total <= maxBytes) { "הקובץ גדול מדי (מקסימום 50MB)" }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
