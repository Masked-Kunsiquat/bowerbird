package shared.ui.components

import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import shared.ui.icons.AppIcons

/**
 * The floating "+ [text]" button of a list. Material hides an extended button's text from screen readers and leaves its
 * name to the icon, so the icon says [text]; without that the button has no name at all.
 */
@Composable
fun AddFab(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        text = { Text(text) },
        icon = { Icon(AppIcons.Add, contentDescription = text) },
        modifier = modifier,
    )
}
