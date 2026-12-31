package shared.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import org.jetbrains.compose.resources.stringResource
import shared.ui.icons.AppIcons
import shared.ui.resources.Res
import shared.ui.resources.fold_collapsed
import shared.ui.resources.fold_expanded

/** A section that opens and closes: a chevron (› closed, ⌄ open) and [text]; read as "Collapsed" or "Expanded". */
@Composable
fun FoldButton(text: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val state = stringResource(if (open) Res.string.fold_expanded else Res.string.fold_collapsed)
    TextButton(onClick = onToggle, modifier = modifier.semantics { stateDescription = state }) {
        Icon(if (open) AppIcons.ExpandMore else AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text)
    }
}
