package com.connect.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import com.connect.app.data.PeopleRepository
import com.connect.app.data.PublicProfile
import kotlinx.coroutines.launch

@Composable
fun PeopleScreen(onSignOut: () -> Unit) {
    val repository = remember { PeopleRepository() }
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<PublicProfile?>(null) }
    var contacts by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var results by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            busy = true
            try {
                profile = repository.myProfile()
                contacts = repository.contacts()
                message = null
            } catch (error: Exception) {
                message = error.message ?: "לא הצלחנו לטעון את הפרופיל ואנשי הקשר"
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("האנשים שלי", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = onSignOut) { Text("התנתקות") }
            }

            profile?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(it.displayName.ifBlank { "הפרופיל שלי" }, fontWeight = FontWeight.SemiBold)
                        Text(it.username?.let { name -> "@$name" } ?: "עדיין לא הוגדר שם משתמש")
                        if (it.bio.isNotBlank()) Text(it.bio)
                    }
                }
            }

            Text("חיפוש משתמשים", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; results = emptyList(); message = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("שם או שם משתמש") },
                placeholder = { Text("הקלד לפחות שתי אותיות") }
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
                LazyColumn(modifier = Modifier.height(180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(results, key = { it.id }) { person ->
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
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(contacts, key = { it.id }) { person ->
                        PersonRow(person = person, actionLabel = "הסרה") {
                            scope.launch {
                                try {
                                    repository.removeContact(person.id)
                                    contacts = contacts.filterNot { it.id == person.id }
                                } catch (error: Exception) {
                                    message = error.message ?: "לא הצלחנו להסיר איש קשר"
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
