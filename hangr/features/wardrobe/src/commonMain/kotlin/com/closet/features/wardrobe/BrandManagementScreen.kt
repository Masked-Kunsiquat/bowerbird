package com.closet.features.wardrobe

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.model.BrandEntity
import com.closet.core.ui.components.StringErrorSnackbarEffect
import com.closet.core.ui.theme.ClosetTheme
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.brand_management_add_brand
import com.closet.features.wardrobe.resources.brand_management_confirm_delete
import com.closet.features.wardrobe.resources.brand_management_delete_blocked_message
import com.closet.features.wardrobe.resources.brand_management_delete_blocked_title
import com.closet.features.wardrobe.resources.brand_management_delete_confirm_message
import com.closet.features.wardrobe.resources.brand_management_delete_confirm_title
import com.closet.features.wardrobe.resources.brand_management_edit_hint
import com.closet.features.wardrobe.resources.brand_management_empty
import com.closet.features.wardrobe.resources.brand_management_new_brand_hint
import com.closet.features.wardrobe.resources.brand_management_ok
import com.closet.features.wardrobe.resources.brand_management_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.AddFab
import shared.ui.components.ConfirmDialog
import shared.ui.components.EmptyState
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

@Composable
fun BrandManagementScreen(
    onBack: () -> Unit,
    viewModel: BrandManagementViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BrandManagementContent(
        uiState = uiState,
        onBack = onBack,
        onSaveBrand = viewModel::saveBrand,
        onRequestDelete = viewModel::requestDelete,
        onConfirmDelete = viewModel::confirmDelete,
        onDismissDialog = viewModel::dismissDialog,
        onErrorConsumed = viewModel::onErrorConsumed,
    )
}

@Composable
internal fun BrandManagementContent(
    uiState: BrandManagementUiState,
    onBack: () -> Unit,
    onSaveBrand: (id: Long?, name: String) -> Unit,
    onRequestDelete: (BrandEntity) -> Unit,
    onConfirmDelete: (Long) -> Unit,
    onDismissDialog: () -> Unit,
    onErrorConsumed: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var editorState by remember { mutableStateOf<BrandEditorState>(BrandEditorState.Idle) }

    val list = rememberLazyListState()
    val adding = editorState is BrandEditorState.Adding
    // The new brand's field is the first row: further down the list, nothing would seem to happen.
    LaunchedEffect(adding) { if (adding) list.scrollToItem(0) }

    StringErrorSnackbarEffect(uiState.errorMessage, snackbarHostState, onErrorConsumed)

    // Close the active row only when a pending save completes successfully.
    // On error the row stays open so the user can correct the input.
    LaunchedEffect(uiState.isLoading) {
        val state = editorState
        val isSaving = when (state) {
            is BrandEditorState.Adding -> state.saving
            is BrandEditorState.Editing -> state.saving
            BrandEditorState.Idle -> false
        }
        if (isSaving && !uiState.isLoading) {
            editorState = if (uiState.errorMessage == null) {
                BrandEditorState.Idle
            } else {
                when (state) {
                    is BrandEditorState.Adding -> state.copy(saving = false)
                    is BrandEditorState.Editing -> state.copy(saving = false)
                    BrandEditorState.Idle -> BrandEditorState.Idle
                }
            }
        }
    }

    SubPageScaffold(
        title = stringResource(Res.string.brand_management_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (editorState == BrandEditorState.Idle) {
                AddFab(
                    onClick = { editorState = BrandEditorState.Adding() },
                    text = stringResource(Res.string.brand_management_add_brand),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            if (editorState is BrandEditorState.Adding) {
                val addState = editorState as BrandEditorState.Adding
                item {
                    BrandInputRow(
                        label = stringResource(Res.string.brand_management_new_brand_hint),
                        text = addState.text,
                        onTextChange = { editorState = addState.copy(text = it) },
                        isSaving = addState.saving,
                        onConfirm = {
                            if (addState.text.isNotBlank()) {
                                editorState = addState.copy(saving = true)
                                onSaveBrand(null, addState.text)
                            }
                        },
                        onCancel = { editorState = BrandEditorState.Idle },
                    )
                    HorizontalDivider()
                }
            }

            if (uiState.brands.isEmpty() && !uiState.isLoading && editorState !is BrandEditorState.Adding) {
                item {
                    EmptyState(stringResource(Res.string.brand_management_empty), Modifier.padding(Spacing.screen))
                }
            }

            items(uiState.brands, key = { it.id }) { brand ->
                val editState = editorState as? BrandEditorState.Editing
                if (editState != null && editState.brandId == brand.id) {
                    BrandInputRow(
                        label = stringResource(Res.string.brand_management_edit_hint),
                        text = editState.text,
                        onTextChange = { editorState = editState.copy(text = it) },
                        isSaving = editState.saving,
                        onConfirm = {
                            if (editState.text.isNotBlank()) {
                                editorState = editState.copy(saving = true)
                                onSaveBrand(brand.id, editState.text)
                            }
                        },
                        onCancel = { editorState = BrandEditorState.Idle },
                    )
                } else {
                    BrandRow(
                        brand = brand,
                        onEditClick = {
                            editorState = BrandEditorState.Editing(brandId = brand.id, text = brand.name)
                        },
                        onDeleteClick = { onRequestDelete(brand) },
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }

    when (val dialog = uiState.dialog) {
        is BrandManagementDialog.ConfirmDelete -> {
            ConfirmDialog(
                title = stringResource(Res.string.brand_management_delete_confirm_title),
                text = stringResource(Res.string.brand_management_delete_confirm_message, dialog.brand.name),
                confirmText = stringResource(Res.string.brand_management_confirm_delete),
                onConfirm = { onConfirmDelete(dialog.brand.id) },
                onDismiss = onDismissDialog,
            )
        }

        is BrandManagementDialog.BlockedDelete -> {
            AlertDialog(
                onDismissRequest = onDismissDialog,
                title = { Text(stringResource(Res.string.brand_management_delete_blocked_title)) },
                text = {
                    Text(
                        pluralStringResource(
                            Res.plurals.brand_management_delete_blocked_message,
                            dialog.itemCount,
                            dialog.brand.name,
                            dialog.itemCount,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismissDialog) {
                        Text(stringResource(Res.string.brand_management_ok))
                    }
                },
            )
        }

        null -> Unit
    }
}
