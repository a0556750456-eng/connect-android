package com.connect.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun PlaceholderSectionScreen(
    title: String,
    subtitle: String,
    sections: List<String>,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    fun openSection(section: String) {
        val intent = when (section) {
            "שפת האפליקציה" -> Intent(
                if (Build.VERSION.SDK_INT >= 33) Settings.ACTION_APP_LOCALE_SETTINGS
                else Settings.ACTION_LOCALE_SETTINGS
            ).apply {
                if (Build.VERSION.SDK_INT >= 33) data = Uri.fromParts("package", context.packageName, null)
            }
            "מצב בהיר או כהה", "גודל טקסט" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "שימוש באחסון", "אחסון האפליקציה", "ניהול קבצי Connect", "מידע על Connect", "הרשאות מצלמה ומיקרופון" ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            "שימוש בנתונים" -> Intent(Settings.ACTION_DATA_USAGE_SETTINGS)
            "הגדרות סוללה לשיחות" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            "התראות שיחות", "הגדרות שיחה" ->
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, "connect_calls")
                }
            "דיווח על בעיה" -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "דיווח על בעיה ב-Connect")
                putExtra(Intent.EXTRA_TEXT, "תיאור הבעיה:\n\nגרסת האפליקציה: ")
            }.let { Intent.createChooser(it, "שליחת דיווח") }
            else -> null
        }
        if (intent == null) {
            Toast.makeText(context, "הפעולה עדיין אינה זמינה באפליקציה", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "לא נמצאה הגדרה מתאימה במכשיר", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "לא ניתן לפתוח את ההגדרה כרגע", Toast.LENGTH_SHORT).show()
        }
    }

    fun isActionAvailable(section: String): Boolean = section in setOf(
        "שפת האפליקציה", "מצב בהיר או כהה", "גודל טקסט", "שימוש באחסון",
        "אחסון האפליקציה", "ניהול קבצי Connect", "מידע על Connect", "הרשאות מצלמה ומיקרופון", "שימוש בנתונים", "הגדרות סוללה לשיחות",
        "התראות שיחות", "הגדרות שיחה", "דיווח על בעיה"
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) TextButton(onClick = onBack) { Text("חזרה") }
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            sections.forEach { section ->
                val available = isActionAvailable(section)
                Surface(
                    modifier = Modifier.fillMaxWidth().then(
                        if (available) Modifier.clickable { openSection(section) } else Modifier
                    ),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(section, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (available) "פתיחת ההגדרה המתאימה במכשיר"
                                else "עדיין לא זמין — נדרשת תמיכה ייעודית בשרת ובאפליקציה",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (available) Text("›", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}
