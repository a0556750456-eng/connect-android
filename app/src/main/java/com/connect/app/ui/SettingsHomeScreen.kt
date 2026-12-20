package com.connect.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class SettingsMenuItem(
    val key: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

@Composable
fun SettingsHomeScreen(onSelect: (String) -> Unit) {
    val groups = listOf(
        "החשבון שלך" to listOf(
            SettingsMenuItem("profile", "הפרופיל שלי", "תמונה, שם, שם משתמש, אודות וטלפון", Icons.Filled.Person),
            SettingsMenuItem("account", "חשבון ואבטחה", "סיסמה, כניסה ומחיקת חשבון", Icons.Filled.Lock),
            SettingsMenuItem("devices", "מכשירים מקושרים", "ניהול מכשירים המחוברים לחשבון", Icons.Filled.Devices)
        ),
        "תקשורת" to listOf(
            SettingsMenuItem("chats", "הודעות וצ׳אטים", "העדפות שיחה, תצוגה ופעולות הודעה", Icons.Filled.Chat),
            SettingsMenuItem("contacts", "אנשי קשר", "ניהול אנשי קשר, חיפוש וסנכרון", Icons.Filled.Group),
            SettingsMenuItem("calls", "שיחות קול ווידאו", "העדפות שיחה, מיקרופון ומצלמה", Icons.Filled.Call),
            SettingsMenuItem("notifications", "התראות וצלילים", "התראות הודעות, שיחות וצלילים", Icons.Filled.Notifications)
        ),
        "התאמה אישית ופרטיות" to listOf(
            SettingsMenuItem("privacy", "פרטיות והרשאות", "נראות, חסומים והרשאות האפליקציה", Icons.Filled.Shield),
            SettingsMenuItem("appearance", "מראה ושפה", "ערכת נושא, עברית ואנגלית", Icons.Filled.Palette),
            SettingsMenuItem("accessibility", "נגישות", "גודל טקסט, ניגודיות והעדפות תצוגה", Icons.Filled.Accessibility)
        ),
        "ניהול ועזרה" to listOf(
            SettingsMenuItem("storage", "אחסון ונתונים", "קבצים, מדיה ושימוש ברשת", Icons.Filled.Storage),
            SettingsMenuItem("updates", "עדכוני אפליקציה", "בדיקת גרסה והתקנת עדכונים", Icons.Filled.SystemUpdate),
            SettingsMenuItem("help", "עזרה ותמיכה", "שאלות נפוצות ודיווח על תקלה", Icons.Filled.Help),
            SettingsMenuItem("about", "אודות Connect", "פרטי האפליקציה, גרסה ומידע", Icons.Filled.Info)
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
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }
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
                            Icon(
                                imageVector = Icons.Filled.ChevronLeft,
                                contentDescription = "פתיחה",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
