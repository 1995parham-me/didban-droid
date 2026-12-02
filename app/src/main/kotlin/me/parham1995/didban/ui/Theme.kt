package me.parham1995.didban.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Green for PASS and "up", red for FAIL and "down"; MaterialTheme has no green. */
@Immutable
data class StatusColors(
    val good: Color,
    val bad: Color,
)

val LocalStatusColors = staticCompositionLocalOf { StatusColors(Color(0xFF2E7D32), Color(0xFFC62828)) }

/** Material 3 with the wallpaper's colours (Android 12 and later, which the floor is above), light or dark. */
@Composable
fun DidbanTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val status =
        if (dark) {
            StatusColors(good = Color(0xFF81C784), bad = Color(0xFFEF9A9A))
        } else {
            StatusColors(good = Color(0xFF2E7D32), bad = Color(0xFFC62828))
        }
    CompositionLocalProvider(LocalStatusColors provides status) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
