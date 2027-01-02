package shared.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Shows a view model's [message] once in [snackbar], then tells it so with [onShown]. In that order:
 * clearing the message first would cancel the snackbar at once. While [inDialog], the open dialog
 * shows the message itself and nothing appears behind it. An empty text (not read yet) is never shown.
 * With an [action] ("Undo") it stays longer, and a tap on that calls [onAction] instead of [onShown].
 * [key] tells apart two messages with the same words.
 */
@Composable
fun ShowMessage(
    snackbar: SnackbarHostState,
    message: String?,
    onShown: () -> Unit,
    inDialog: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
    key: Any? = null,
) {
    val shown by rememberUpdatedState(onShown)
    val acted by rememberUpdatedState(onAction)
    LaunchedEffect(snackbar, message, inDialog, action, key) {
        if (message.isNullOrEmpty() || inDialog || action?.isEmpty() == true) return@LaunchedEffect
        val duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long
        if (snackbar.showSnackbar(message, action, duration = duration) == SnackbarResult.ActionPerformed) acted() else shown()
    }
}
