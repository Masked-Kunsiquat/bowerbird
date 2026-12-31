package shared.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import shared.ui.resources.Res
import shared.ui.resources.cancel

/**
 * The yes/no confirmation every destructive action goes through: [title], an optional [text], the
 * action [confirmText] (tagged `confirm-delete`) and [dismissText] (tagged `confirm-cancel`).
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String?,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String = stringResource(Res.string.cancel),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm-delete")) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("confirm-cancel")) { Text(dismissText) } },
    )
}
