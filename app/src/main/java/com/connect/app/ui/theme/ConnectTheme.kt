package com.connect.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val ConnectLightColors = lightColorScheme(
    primary = Color(0xFF315BE8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5ECFF),
    onPrimaryContainer = Color(0xFF142B69),
    secondary = Color(0xFF0F9D91),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F5F0),
    onSecondaryContainer = Color(0xFF063F3A),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF172033),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFEDF1F7),
    onSurfaceVariant = Color(0xFF65718A),
    outline = Color(0xFFD7DEEA),
    outlineVariant = Color(0xFFE7EBF2),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFEDEA),
    onErrorContainer = Color(0xFF690005)
)

private val ConnectDarkColors = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF172D70),
    primaryContainer = Color(0xFF29469A),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF80D8CC),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF145B53),
    onSecondaryContainer = Color(0xFFB4F1E8),
    background = Color(0xFF090D16),
    onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFE8ECF5),
    surfaceVariant = Color(0xFF202B3D),
    onSurfaceVariant = Color(0xFFB1BDD0),
    outline = Color(0xFF45536A),
    outlineVariant = Color(0xFF303C50)
)

private val ConnectShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun ConnectTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) ConnectDarkColors else ConnectLightColors,
        typography = Typography(),
        shapes = ConnectShapes,
        content = content
    )
}
