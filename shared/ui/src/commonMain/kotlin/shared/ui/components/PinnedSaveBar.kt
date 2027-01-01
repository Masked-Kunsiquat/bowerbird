package shared.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import shared.ui.theme.Spacing

/**
 * The bottom of a full-screen form: an optional error line over a pinned, full-width Save. Save steps aside while the
 * keyboard leaves too little height (a phone held sideways), or it would cover the field being typed in.
 */
@Composable
fun PinnedSaveBar(
    saveText: String,
    enabled: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    errorModifier: Modifier = Modifier,
    saveModifier: Modifier = Modifier,
) {
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val hasRoom by remember(window, density, keyboard) {
        derivedStateOf { with(density) { saveHasRoom(window.containerSize.height.toDp(), keyboard.getBottom(density).toDp()) } }
    }
    Column(modifier) {
        if (error != null) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen).then(errorModifier),
            )
        }
        if (hasRoom) {
            Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
                Button(
                    onClick = onSave,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.item)
                        .heightIn(min = 56.dp).then(saveModifier),
                ) { Text(saveText) }
            }
        }
    }
}

/** Without a keyboard Save always shows, however small the window: nothing else would save. */
internal fun saveHasRoom(window: Dp, keyboard: Dp): Boolean = keyboard <= 0.dp || window - keyboard >= 240.dp
