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
            "פרופיל" to "שם, תמונה, אודות ומספר טלפון",
            "חשבון" to "סיסמה, אבטחה ומחיקת חשבון",
            "פרטיות" to "נראות, חסימות והרשאות",
            "שיחות" to "רקע, גיבוי וניהול שיחות",
            "התראות" to "הודעות, צלילים ושיחות",
            "אחסון ונתונים" to "שימוש בנתונים וניהול קבצים",
            "מראה ושפה" to "עברית, אנגלית ומראה האפליקציה",
            "מכשירים מקושרים" to "ניהול מכשירים מחוברים",
            "עזרה ותמיכה" to "מרכז עזרה, דיווח ומידע על האפליקציה"
        )
        items.forEach { (title, description) ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(title) },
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
