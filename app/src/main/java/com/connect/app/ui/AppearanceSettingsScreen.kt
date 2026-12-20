package com.connect.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.connect.app.data.AppPreferences
import androidx.compose.ui.platform.LocalContext

@Composable
fun AppearanceSettingsScreen(
    onBack: () -> Unit,
    onDarkThemeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var darkTheme by remember { mutableStateOf(AppPreferences.isDarkTheme(context)) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("חזרה להגדרות") }
        Text("מראה ושפה", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "בחר את התצוגה של Connect. הבחירה נשמרת במכשיר ותישאר גם לאחר סגירת האפליקציה.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("מצב כהה AMOLED", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (darkTheme) "מצב כהה פעיל" else "מצב בהיר פעיל",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = darkTheme,
                    onCheckedChange = { enabled ->
                        darkTheme = enabled
                        AppPreferences.setDarkTheme(context, enabled)
                        onDarkThemeChange(enabled)
                    }
                )
            }
        }
        Text(
            "שינוי השפה וגודל הטקסט מתבצע דרך הגדרות Android, כדי להשתמש בשפות ובנגישות שהמכשיר תומך בהן.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
