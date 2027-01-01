package shared.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** An app's own colors, for phones that take none from the wallpaper. */
class ThemeColors(val light: ColorScheme, val dark: ColorScheme)

/**
 * The look both apps share. Where the platform has dynamic color (Android 12+) and [dynamicColor] is true, the
 * colors come from the wallpaper; otherwise they are [colors]. An app that always wants its own
 * look passes `dynamicColor = false`. The type, the status tones and the system bars stay the same.
 */
@Composable
fun SharedTheme(
    colors: ThemeColors,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = (if (dynamicColor) platformDynamicColorScheme(darkTheme) else null)
        ?: if (darkTheme) colors.dark else colors.light

    SystemBarAppearance(darkTheme)

    CompositionLocalProvider(LocalStatusColors provides if (darkTheme) darkStatusColors else lightStatusColors) {
        MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
    }
}
