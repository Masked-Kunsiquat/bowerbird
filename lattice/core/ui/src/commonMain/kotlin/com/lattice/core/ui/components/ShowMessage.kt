package com.lattice.core.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Shows a view model's [message] once in [snackbar], then tells it so with [onShown]. In that order:
 * clearing the message first would cancel the snackbar at once. While [inDialog], the open dialog
 * shows the message itself and nothing appears behind it. An empty text (not read yet) is never shown.
 */
@Composable
fun ShowMessage(snackbar: SnackbarHostState, message: String?, onShown: () -> Unit, inDialog: Boolean = false) {
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(snackbar, message, inDialog) {
        if (message.isNullOrEmpty() || inDialog) return@LaunchedEffect
        snackbar.showSnackbar(message)
        shown()
    }
}
