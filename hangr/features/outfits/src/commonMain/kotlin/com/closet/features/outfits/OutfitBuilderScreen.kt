package com.closet.features.outfits

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.outfits_builder_name_hint
import com.closet.features.outfits.resources.outfits_builder_save
import com.closet.features.outfits.resources.outfits_builder_save_error
import com.closet.features.outfits.resources.outfits_builder_title
import com.closet.features.outfits.resources.outfits_builder_title_edit
import com.closet.features.outfits.resources.outfits_builder_update_error
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.PinnedSaveBar
import shared.ui.components.SubPageScaffold

/**
 * Screen for creating a new outfit by selecting items and giving the outfit a name.
 *
 * @param onBack Called when the user presses back or after a successful save.
 * @param onAddItems Called when the user taps "Add pieces" — caller navigates to [WardrobePickerScreen].
 */
@Composable
fun OutfitBuilderScreen(
    onBack: () -> Unit,
    onAddItems: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OutfitBuilderViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = stringResource(Res.string.outfits_builder_save_error)

    val updateErrorMessage = stringResource(Res.string.outfits_builder_update_error)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                OutfitBuilderEvent.SaveSuccess -> onBack()

                OutfitBuilderEvent.SaveError -> snackbarHostState.showSnackbar(
                    if (uiState.isEditing) updateErrorMessage else errorMessage,
                )
            }
        }
    }

    OutfitBuilderContent(
        uiState = uiState,
        resolveImagePath = viewModel::resolveImagePath,
        onBack = onBack,
        onSave = viewModel::save,
        onNameChange = viewModel::updateName,
        onAddItems = onAddItems,
        onRemoveMember = viewModel::removeMember,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
internal fun OutfitBuilderContent(
    uiState: OutfitBuilderUiState,
    resolveImagePath: (String?) -> String?,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onNameChange: (String) -> Unit,
    onAddItems: () -> Unit,
    onRemoveMember: (Long) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    SubPageScaffold(
        title = stringResource(if (uiState.isEditing) Res.string.outfits_builder_title_edit else Res.string.outfits_builder_title),
        onBack = onBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            PinnedSaveBar(
                saveText = stringResource(Res.string.outfits_builder_save),
                enabled = uiState.canSave,
                onSave = {
                    focusManager.clearFocus()
                    onSave()
                },
            )
        },
    ) { padding ->
        OutfitComposition(
            members = uiState.members,
            onRemoveMember = onRemoveMember,
            onAddItems = onAddItems,
            resolveImagePath = resolveImagePath,
            modifier = Modifier.padding(padding),
        ) {
            OutlinedTextField(
                value = uiState.name,
                onValueChange = onNameChange,
                label = { Text(stringResource(Res.string.outfits_builder_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
