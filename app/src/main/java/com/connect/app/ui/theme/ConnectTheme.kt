package com.connect.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val ConnectColors = lightColorScheme(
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

private val ConnectShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun ConnectTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ConnectColors,
        typography = Typography(),
        shapes = ConnectShapes,
        content = content
    )
}
