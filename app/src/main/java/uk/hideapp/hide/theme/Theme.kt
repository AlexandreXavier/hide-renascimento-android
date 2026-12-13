package uk.hideapp.hide.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * The HIDE green in Material 3 (ADR-0002): a static scheme, light or dark as the system is, and never
 * the colours of the wallpaper. The system's font and shapes.
 */
@Composable
fun HideTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme,
        content = content,
    )
}
