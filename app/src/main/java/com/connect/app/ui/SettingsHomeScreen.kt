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

@Composable
fun SettingsHomeScreen(onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("הגדרות", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("כל נושא נמצא במסך נפרד כדי שיהיה קל למצוא ולנהל אותו.")
        val items = listOf(
            "profile" to "פרופיל|שם, תמונה, אודות ומספר טלפון",
            "account" to "חשבון|סיסמה, אבטחה ומחיקת חשבון",
            "privacy" to "פרטיות|נראות, חסימות והרשאות",
            "calls" to "שיחות|רקע, גיבוי וניהול שיחות",
            "notifications" to "התראות|הודעות, צלילים ושיחות",
            "storage" to "אחסון ונתונים|שימוש בנתונים וניהול קבצים",
            "appearance" to "מראה ושפה|עברית, אנגלית ומראה האפליקציה",
            "devices" to "מכשירים מקושרים|ניהול מכשירים מחוברים",
            "help" to "עזרה ותמיכה|מרכז עזרה, דיווח ומידע על האפליקציה"
        )
        items.forEach { (key, value) ->\n            val parts = value.split("|", limit = 2)\n            val title = parts[0]\n            val description = parts.getOrElse(1) { "" }
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(key) },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("›", style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
    }
}
