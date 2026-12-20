package com.connect.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class SettingsMenuItem(
    val key: String,
    val title: String,
    val description: String
)

@Composable
fun SettingsHomeScreen(onSelect: (String) -> Unit) {
    val groups = listOf(
        "החשבון שלך" to listOf(
            SettingsMenuItem("profile", "הפרופיל שלי", "תמונה, שם, שם משתמש, אודות וטלפון"),
            SettingsMenuItem("account", "חשבון ואבטחה", "סיסמה, כניסה ומחיקת חשבון"),
            SettingsMenuItem("devices", "מכשירים מקושרים", "ניהול מכשירים המחוברים לחשבון")
        ),
        "תקשורת" to listOf(
            SettingsMenuItem("chats", "הודעות וצ׳אטים", "העדפות שיחה, תצוגה ופעולות הודעה"),
            SettingsMenuItem("contacts", "אנשי קשר", "ניהול אנשי קשר, חיפוש וסנכרון"),
            SettingsMenuItem("calls", "שיחות קול ווידאו", "העדפות שיחה, מיקרופון ומצלמה"),
            SettingsMenuItem("notifications", "התראות וצלילים", "התראות הודעות, שיחות וצלילים")
        ),
        "התאמה אישית ופרטיות" to listOf(
            SettingsMenuItem("privacy", "פרטיות והרשאות", "נראות, חסומים והרשאות האפליקציה"),
            SettingsMenuItem("appearance", "מראה ושפה", "ערכת נושא, עברית ואנגלית"),
            SettingsMenuItem("accessibility", "נגישות", "גודל טקסט, ניגודיות והעדפות תצוגה")
        ),
        "ניהול ועזרה" to listOf(
            SettingsMenuItem("storage", "אחסון ונתונים", "קבצים, מדיה ושימוש ברשת"),
            SettingsMenuItem("updates", "עדכוני אפליקציה", "בדיקת גרסה והתקנת עדכונים"),
            SettingsMenuItem("help", "עזרה ותמיכה", "שאלות נפוצות ודיווח על תקלה"),
            SettingsMenuItem("about", "אודות Connect", "פרטי האפליקציה, גרסה ומידע")
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("הגדרות", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "ניהול החשבון, השיחות וההעדפות שלך במקום אחד.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        groups.forEach { (groupTitle, items) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    groupTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                items.forEach { item ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(item.key) },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "‹",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
