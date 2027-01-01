package com.closet.core.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.Flow
import shared.ui.text.UiText
import shared.ui.text.resolve

/**
 * Collects a [Flow] of [UiText]s and shows each as a Snackbar.
 *
 * Place this alongside the [SnackbarHost] in your Scaffold:
 * ```
 * val snackbarHostState = remember { SnackbarHostState() }
 * UserMessageSnackbarEffect(viewModel.actionError, snackbarHostState)
 * Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { ... }
 * ```
 */
@Composable
fun UserMessageSnackbarEffect(
    messages: Flow<UiText>,
    snackbarHostState: SnackbarHostState,
) {
    LaunchedEffect(messages) {
        messages.collect { message ->
            snackbarHostState.showSnackbar(message.resolve())
        }
    }
}

/**
 * Shows a Snackbar when [errorMessage] is non-null, then calls [onErrorConsumed] to clear it.
 *
 * Use for ViewModels that expose a nullable [String] error field.
 */
@Composable
fun StringErrorSnackbarEffect(
    errorMessage: String?,
    snackbarHostState: SnackbarHostState,
    onErrorConsumed: () -> Unit,
) {
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            onErrorConsumed()
        }
    }
}
