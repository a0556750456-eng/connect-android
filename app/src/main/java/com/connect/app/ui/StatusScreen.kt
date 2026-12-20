package com.connect.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.connect.app.data.PeopleRepository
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
    val peopleRepository = remember { PeopleRepository() }
    val currentUserId = remember { repository.currentUserId() }
    val scope = rememberCoroutineScope()
    var statuses by remember { mutableStateOf<List<StatusItem>>(emptyList()) }
    var myProfile by remember { mutableStateOf<PublicProfile?>(null) }
    var caption by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var viewingGroups by remember { mutableStateOf<List<List<StatusItem>>>(emptyList()) }
    var viewingGroupIndex by remember { mutableStateOf(0) }
    var viewingStatuses by remember { mutableStateOf<List<StatusItem>?>(null) }
    var viewingIndex by remember { mutableStateOf(0) }
    var forwardingStatus by remember { mutableStateOf<StatusUpdate?>(null) }
    var showComposer by remember { mutableStateOf(false) }
    var audienceMode by remember { mutableStateOf("contacts") }
    var selectedAudienceIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var mutedAuthorIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMutedDialog by remember { mutableStateOf(false) }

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
                mutedAuthorIds = repository.loadMutedAuthorIds()
            } catch (error: Exception) {
                errorText = error.message ?: "לא ניתן לטעון סטטוסים"
            } finally {
                loading = false
            }
        }
    }

    fun markViewed(item: StatusItem) {
        scope.launch {
            runCatching { repository.markViewed(item.update.id) }
            statuses = statuses.map { current ->
                if (current.update.id == item.update.id) current.copy(viewedByMe = true) else current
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

    LaunchedEffect(Unit) {
        refresh()
        myProfile = runCatching { peopleRepository.myProfile() }.getOrNull()
    }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showMutedDialog = true }) { Text("מושתקים (${mutedAuthorIds.size})") }
                TextButton(onClick = { refresh() }, enabled = !loading) { Text("רענון") }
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

        val groupedStatuses = statuses
            .groupBy { it.update.authorId }
            .map { (_, items) -> items.sortedBy { it.update.createdAt } }
            .sortedByDescending { group -> group.last().update.createdAt }

        if (!loading && groupedStatuses.isEmpty()) {
            Text("עדיין אין עדכונים. אפשר לפרסם את הראשון שלך.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            groupedStatuses.forEach { group ->
                val latest = group.last()
                val author = latest.author
                val isMine = latest.update.authorId == currentUserId
                val hasUnseen = group.any { !it.viewedByMe }
                Column(
                    modifier = Modifier.width(76.dp).clickable {
                        val firstUnseen = group.indexOfFirst { !it.viewedByMe }
                        viewingIndex = if (firstUnseen >= 0) firstUnseen else 0
                        viewingGroups = groupedStatuses
                        viewingGroupIndex = groupedStatuses.indexOf(group)
                        viewingStatuses = group
                        markViewed(group[viewingIndex])
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier.size(68.dp).border(
                            width = 2.5.dp,
                            color = if (hasUnseen) Color(0xFF20B86A) else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        ).padding(4.dp)
                    ) {
                        val avatar = remember(author?.avatarPath) {
                            peopleRepository.avatarUrl(author?.avatarPath)
                        }
                        if (avatar != null) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = author?.displayName ?: "תמונת פרופיל",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        (author?.displayName?.firstOrNull()?.toString() ?: "?"),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        if (isMine) "הסטטוס שלי" else author?.displayName?.ifBlank { "איש קשר" } ?: "איש קשר",
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            if (groupedStatuses.none { it.first().update.authorId == currentUserId }) {
                Column(
                    modifier = Modifier.width(76.dp).clickable { showComposer = true },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(68.dp)) {
                        val myAvatar = remember(myProfile?.avatarPath) {
                            peopleRepository.avatarUrl(myProfile?.avatarPath)
                        }
                        if (myAvatar != null) {
                            AsyncImage(
                                model = myAvatar,
                                contentDescription = "תמונת הפרופיל שלי",
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxSize().border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(myProfile?.displayName?.take(1) ?: "+", style = MaterialTheme.typography.headlineMedium)
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier.size(22.dp).align(Alignment.BottomEnd)
                                .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Text("הסטטוס שלי", maxLines = 1, style = MaterialTheme.typography.labelSmall)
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

    if (showMutedDialog) {
        AlertDialog(
            onDismissRequest = { showMutedDialog = false },
            title = { Text("סטטוסים מושתקים") },
            text = {
                if (mutedAuthorIds.isEmpty()) {
                    Text("אין אנשי קשר מושתקים כרגע.")
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        mutedAuthorIds.forEach { mutedId ->
                            val person = contacts.firstOrNull { it.id == mutedId }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(person?.displayName?.ifBlank { "איש קשר" } ?: "איש קשר")
                                TextButton(onClick = {
                                    scope.launch {
                                        busy = true
                                        try {
                                            repository.unmuteAuthor(mutedId)
                                            mutedAuthorIds = mutedAuthorIds - mutedId
                                            refresh()
                                        } catch (error: Exception) {
                                            errorText = error.message ?: "לא ניתן לבטל השתקה"
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }) { Text("בטל השתקה") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMutedDialog = false }) { Text("סגירה") } }
        )
    }

    viewingStatuses?.let { sequence ->
        val item = sequence.getOrNull(viewingIndex)
        if (item == null) {
            viewingStatuses = null
        } else {
            Dialog(
                onDismissRequest = { viewingStatuses = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().background(Color.Black)
                ) {
                    val avatar = remember(item.author?.avatarPath) {
                        peopleRepository.avatarUrl(item.author?.avatarPath)
                    }
                    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            sequence.forEachIndexed { index, _ ->
                                Box(
                                    modifier = Modifier.weight(1f).height(3.dp)
                                        .background(if (index <= viewingIndex) Color.White else Color.DarkGray)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (avatar != null) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = null,
                                    modifier = Modifier.size(38.dp).clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Surface(modifier = Modifier.size(38.dp), shape = CircleShape, color = Color.DarkGray) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(item.author?.displayName?.take(1) ?: "?", color = Color.White)
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(item.author?.displayName ?: "סטטוס", color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(item.update.createdAt, color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (item.update.authorId != currentUserId) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                repository.muteAuthor(item.update.authorId)
                                                viewingStatuses = null
                                                refresh()
                                            } catch (error: Exception) {
                                                errorText = error.message ?: "לא ניתן להשתיק את איש הקשר"
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }) { Text("השתק", color = Color.White) }
                                }
                                TextButton(onClick = { viewingStatuses = null }) { Text("סגירה", color = Color.White) }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                item.update.mediaType == "image" && item.mediaUrl != null -> AsyncImage(
                                    model = item.mediaUrl,
                                    contentDescription = "תמונה בסטטוס",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                                item.update.mediaType == "video" && item.mediaUrl != null -> Button(onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(item.mediaUrl), "video/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    })
                                }) { Text("הפעלת הסרטון") }
                                item.update.textContent.isNotBlank() -> Text(
                                    item.update.textContent,
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                else -> Text("לא ניתן להציג את העדכון", color = Color.White)
                            }
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                                        if (viewingIndex > 0) {
                                            viewingIndex--
                                            markViewed(sequence[viewingIndex])
                                        } else if (viewingGroupIndex > 0) {
                                            viewingGroupIndex--
                                            val previousGroup = viewingGroups[viewingGroupIndex]
                                            viewingStatuses = previousGroup
                                            viewingIndex = previousGroup.lastIndex
                                            markViewed(previousGroup[viewingIndex])
                                        }
                                    }
                                )
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                                        if (viewingIndex < sequence.lastIndex) {
                                            viewingIndex++
                                            markViewed(sequence[viewingIndex])
                                        } else if (viewingGroupIndex < viewingGroups.lastIndex) {
                                            viewingGroupIndex++
                                            val nextGroup = viewingGroups[viewingGroupIndex]
                                            val firstUnseen = nextGroup.indexOfFirst { !it.viewedByMe }
                                            viewingIndex = if (firstUnseen >= 0) firstUnseen else 0
                                            viewingStatuses = nextGroup
                                            markViewed(nextGroup[viewingIndex])
                                        } else {
                                            viewingStatuses = null
                                        }
                                    }
                                )
                            }
                        }
                        if (item.update.textContent.isNotBlank() && item.update.mediaType != "text") {
                            Text(item.update.textContent, color = Color.White, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.update.authorId == currentUserId) {
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { repository.deleteStatus(item.update) }
                                            .onFailure { errorText = it.message ?: "לא ניתן למחוק את הסטטוס" }
                                        viewingStatuses = null
                                        refresh()
                                    }
                                }) { Text("מחיקה", color = Color.White) }
                                Text("צפיות: ${item.viewerCount}", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                            } else {
                                TextButton(onClick = {
                                    forwardingStatus = item.update
                                    viewingStatuses = null
                                }) { Text("העברה", color = Color.White) }
                            }
                            Text("${viewingIndex + 1} / ${sequence.size}", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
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
