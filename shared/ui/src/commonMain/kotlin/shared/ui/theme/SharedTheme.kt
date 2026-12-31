package shared.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** An app's own colors, for phones that take none from the wallpaper. */
class ThemeColors(val light: ColorScheme, val dark: ColorScheme) {
    companion object {
        /** What an app gets that hands [SharedTheme] none of its own. */
        val Default = ThemeColors(light = defaultLightScheme, dark = defaultDarkScheme)
    }
}

/**
 * The look both apps share. Where the platform has dynamic color (Android 12+) and [dynamicColor] is true, the
 * colors come from the wallpaper; otherwise they are [colors]. An app that wants its own look passes both:
 * `SharedTheme(dynamicColor = false, colors = …)`. The type, the status tones and the system bars stay the same.
 */
@Composable
fun SharedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    colors: ThemeColors = ThemeColors.Default,
    content: @Composable () -> Unit,
) {
    val colorScheme = (if (dynamicColor) platformDynamicColorScheme(darkTheme) else null)
        ?: if (darkTheme) colors.dark else colors.light

    SystemBarAppearance(darkTheme)

    CompositionLocalProvider(LocalStatusColors provides if (darkTheme) darkStatusColors else lightStatusColors) {
        MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
    }
}
