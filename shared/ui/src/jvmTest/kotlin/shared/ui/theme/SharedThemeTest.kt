package shared.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** Which colors a screen gets. The desktop has no wallpaper colors, like a phone before Android 12. */
@OptIn(ExperimentalTestApi::class)
class SharedThemeTest {
    private class Seen(val scheme: ColorScheme, val status: StatusColors, val titleSize: Float)

    private fun seen(theme: @Composable (content: @Composable () -> Unit) -> Unit): Seen {
        var seen: Seen? = null
        runComposeUiTest {
            setContent {
                theme { seen = Seen(MaterialTheme.colorScheme, LocalStatusColors.current, MaterialTheme.typography.titleLarge.fontSize.value) }
            }
            waitForIdle()
        }
        return checkNotNull(seen)
    }

    @Test fun withoutWallpaperColorsEachModeHasItsDefaults() {
        val light = seen { SharedTheme(darkTheme = false, content = it) }
        assertEquals(ThemeColors.Default.light.background, light.scheme.background)
        assertSame(lightStatusColors, light.status)
        assertEquals(Typography.titleLarge.fontSize.value, light.titleSize)

        val dark = seen { SharedTheme(darkTheme = true, content = it) }
        assertEquals(ThemeColors.Default.dark.background, dark.scheme.background)
        assertSame(darkStatusColors, dark.status)
    }

    @Test fun anAppsOwnColorsWinOverTheDefaults() {
        val own = ThemeColors(light = lightColorScheme(), dark = darkColorScheme())
        assertEquals(own.light.primary, seen { SharedTheme(darkTheme = false, dynamicColor = false, colors = own, content = it) }.scheme.primary)
        assertEquals(own.dark.primary, seen { SharedTheme(darkTheme = true, dynamicColor = false, colors = own, content = it) }.scheme.primary)
    }
}
