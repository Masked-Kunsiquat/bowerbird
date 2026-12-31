package shared.ui.testing

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import shared.ui.theme.LocalStatusColors
import shared.ui.theme.darkStatusColors
import shared.ui.theme.lightStatusColors

/** Stands for an app's theme: Material's own colors and the status tones. */
@Composable
internal fun TestTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStatusColors provides if (darkTheme) darkStatusColors else lightStatusColors) {
        MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme(), content = content)
    }
}
