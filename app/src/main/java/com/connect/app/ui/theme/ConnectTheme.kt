package com.connect.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Connect uses a calm teal/green communication palette inspired by familiar messaging apps.
private val ConnectLightColors = lightColorScheme(
    primary = Color(0xFF087F70),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F5EE),
    onPrimaryContainer = Color(0xFF063F38),
    secondary = Color(0xFF477B72),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1F0EC),
    onSecondaryContainer = Color(0xFF173D36),
    background = Color(0xFFF4F7F6),
    onBackground = Color(0xFF172321),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF172321),
    surfaceVariant = Color(0xFFEAF0EE),
    onSurfaceVariant = Color(0xFF65736F),
    outline = Color(0xFFD5DFDB),
    outlineVariant = Color(0xFFE5ECE9),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFEDEA),
    onErrorContainer = Color(0xFF690005)
)

private val ConnectDarkColors = darkColorScheme(
    primary = Color(0xFF00A884),
    onPrimary = Color(0xFF002F28),
    primaryContainer = Color(0xFF075E54),
    onPrimaryContainer = Color(0xFFD0F5EB),
    secondary = Color(0xFF80CBC0),
    onSecondary = Color(0xFF003730),
    secondaryContainer = Color(0xFF174D45),
    onSecondaryContainer = Color(0xFFB8E9DF),
    background = Color(0xFF0B141A),
    onBackground = Color(0xFFE9F0EE),
    surface = Color(0xFF111B21),
    onSurface = Color(0xFFE9F0EE),
    surfaceVariant = Color(0xFF202C33),
    onSurfaceVariant = Color(0xFFB0BFBA),
    outline = Color(0xFF40514B),
    outlineVariant = Color(0xFF2C3A35),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val ConnectShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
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
