package com.connect.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.connect.app.data.ProfileDto
import com.connect.app.data.ProfileRepository
import kotlinx.coroutines.launch

private enum class HomeTab { PROFILE, SEARCH, CONTACTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContactsScreen(email: String, onSignOut: () -> Unit) {
    val repository = remember { ProfileRepository() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(HomeTab.PROFILE) }
    var contacts by remember { mutableStateOf<List<ProfileDto>>(emptyList()) }
    var results by remember { mutableStateOf<List<ProfileDto>>(emptyList()) }
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun loadData() {
        scope.launch {
            loading = true
            try {
                val p = repository.getMyProfile()
                displayName = p.display_name
                username = p.username.orEmpty()
                bio = p.bio
                contacts = repository.getContacts()
            } catch (e: Exception) {
                message = e.message ?: "לא הצלחנו לטעון את הנתונים."
                isError = true
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(Unit) { loadData() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Connect", fontWeight = FontWeight.Bold) },
            actions = { TextButton(onClick = onSignOut) { Text("התנתקות") } }
        )
    }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("ברוך הבא ל-Connect", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(email, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { tab = HomeTab.PROFILE; message = null }) { Text("הפרופיל שלי") }
                TextButton(onClick = { tab = HomeTab.SEARCH; message = null }) { Text("חיפוש") }
                TextButton(onClick = { tab = HomeTab.CONTACTS; loadData(); message = null }) {
                    Text("אנשי קשר (${contacts.size})")
                }
            }

            if (loading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else when (tab) {
                HomeTab.PROFILE -> {
                    Text("הפרופיל שלי", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(displayName, { displayName = it }, label = { Text("שם לתצוגה") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        username, { username = it.filter { c -> c.isLetterOrDigit() || c == '_' }.lowercase() },
                        label = { Text("שם משתמש") }, prefix = { Text("@") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(bio, { bio = it.take(160) }, label = { Text("אודות") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true; message = null
                            scope.launch {
                                try {
                                    repository.updateMyProfile(displayName, username, bio)
                                    message = "הפרופיל נשמר בהצלחה."
                                    isError = false
                                } catch (e: Exception) {
                                    message = if (e.message.orEmpty().contains("duplicate", true)) "שם המשתמש כבר תפוס." else e.message ?: "שמירת הפרופיל נכשלה."
                                    isError = true
                                } finally { busy = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "שומר..." else "שמירת פרופיל") }
                    Text("שם משתמש ייחודי מאפשר לאחרים למצוא אותך.", style = MaterialTheme.typography.bodySmall)
                }
                HomeTab.SEARCH -> {
                    Text("מציאת משתמשים", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        searchText, { searchText = it },
                        label = { Text("חיפוש לפי שם משתמש") },
                        placeholder = { Text("לדוגמה: connect_user") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !busy && searchText.trim().length >= 3,
                        onClick = {
                            busy = true; message = null
                            scope.launch {
                                try {
                                    results = repository.searchUsers(searchText)
                                    message = if (results.isEmpty()) "לא נמצאו משתמשים מתאימים." else null
                                    isError = false
                                } catch (e: Exception) {
                                    message = e.message ?: "החיפוש נכשל."
                                    isError = true
                                } finally { busy = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "מחפש..." else "חיפוש") }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(results, key = { it.id }) { user ->
                            UserCard(user, if (contacts.any { it.id == user.id }) "נוסף" else "הוסף") {
                                scope.launch {
                                    busy = true
                                    try {
                                        repository.addContact(user.id)
                                        contacts = repository.getContacts()
                                        message = "המשתמש נוסף לאנשי הקשר."
                                        isError = false
                                    } catch (e: Exception) {
                                        message = e.message ?: "לא הצלחנו להוסיף איש קשר."
                                        isError = true
                                    } finally { busy = false }
                                }
                            }
                        }
                    }
                }
                HomeTab.CONTACTS -> {
                    Text("אנשי הקשר שלי", style = MaterialTheme.typography.titleLarge)
                    if (contacts.isEmpty()) Text("עדיין אין אנשי קשר. אפשר למצוא משתמשים בלשונית החיפוש.")
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(contacts, key = { it.id }) { user ->
                            UserCard(user, "הסר") {
                                scope.launch {
                                    busy = true
                                    try {
                                        repository.removeContact(user.id)
                                        contacts = repository.getContacts()
                                        message = "איש הקשר הוסר."
                                        isError = false
                                    } catch (e: Exception) {
                                        message = e.message ?: "לא הצלחנו להסיר איש קשר."
                                        isError = true
                                    } finally { busy = false }
                                }
                            }
                        }
                    }
                }
            }
            message?.let { Text(it, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun UserCard(user: ProfileDto, action: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(user.display_name.ifBlank { "משתמש Connect" }, fontWeight = FontWeight.SemiBold)
                Text("@${user.username.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                if (user.bio.isNotBlank()) Text(user.bio, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
