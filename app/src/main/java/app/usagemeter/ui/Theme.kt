package app.usagemeter.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFFD97757),
    onPrimary = Color.White,
    background = Color(0xFFFAF9F5),
    onBackground = Color(0xFF1F1E1D),
    surface = Color.White,
    onSurface = Color(0xFF1F1E1D),
    surfaceVariant = Color(0xFFEFEDE6),
    onSurfaceVariant = Color(0xFF6B6860),
    errorContainer = Color(0xFFFBE3DE),
    onErrorContainer = Color(0xFF5A1D12),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE08A6B),
    onPrimary = Color(0xFF1F1E1D),
    background = Color(0xFF1F1E1D),
    onBackground = Color(0xFFF2F0EA),
    surface = Color(0xFF2B2A28),
    onSurface = Color(0xFFF2F0EA),
    surfaceVariant = Color(0xFF3A3936),
    onSurfaceVariant = Color(0xFFB5B2A8),
    errorContainer = Color(0xFF5A2A22),
    onErrorContainer = Color(0xFFFBE3DE),
)

@Composable
fun UsageTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
