package com.closet.features.wardrobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.model.ClothingStatus
import com.closet.core.ui.components.UserMessageSnackbarEffect
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_favorite
import com.closet.core.ui.resources.ic_symbol_favorite_filled
import com.closet.core.ui.util.IconMapper
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_cancel
import com.closet.features.wardrobe.resources.wardrobe_change_status
import com.closet.features.wardrobe.resources.wardrobe_colors
import com.closet.features.wardrobe.resources.wardrobe_delete
import com.closet.features.wardrobe.resources.wardrobe_delete_item_confirmation
import com.closet.features.wardrobe.resources.wardrobe_delete_item_title
import com.closet.features.wardrobe.resources.wardrobe_edit
import com.closet.features.wardrobe.resources.wardrobe_error_load_failed
import com.closet.features.wardrobe.resources.wardrobe_favorite
import com.closet.features.wardrobe.resources.wardrobe_log_wear_success
import com.closet.features.wardrobe.resources.wardrobe_materials
import com.closet.features.wardrobe.resources.wardrobe_more
import com.closet.features.wardrobe.resources.wardrobe_occasions
import com.closet.features.wardrobe.resources.wardrobe_patterns
import com.closet.features.wardrobe.resources.wardrobe_redetect_colors
import com.closet.features.wardrobe.resources.wardrobe_seasons
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.ConfirmDialog
import shared.ui.components.SubPageScaffold
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

/** The details that are picked from a list. */
internal enum class AttributePicker { SEASONS, OCCASIONS, COLORS, MATERIALS, PATTERNS }

/**
 * Screen displaying full details for a single clothing item.
 *
 * The page itself is [ClothingDetailContent]; this holds its bar, its dialogs and the lists its
 * details are picked from.
 *
 * @param onBack Callback to return to the previous screen.
 * @param onEdit Callback to navigate to the edit form for this item.
 * @param onNavigateToJournal Callback to navigate to a specific date in the Outfit Journal.
 * @param onShowAllWears Opens every day the item was worn on its own page.
 * @param viewModel Koin-provided [ClothingDetailViewModel].
 */
@Composable
fun ClothingDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onNavigateToJournal: (date: String) -> Unit = {},
    onShowAllWears: (Long) -> Unit = {},
    viewModel: ClothingDetailViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val redetectState by viewModel.redetectState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    UserMessageSnackbarEffect(viewModel.actionError, snackbarHostState)

    val logWearSuccessMessage = stringResource(Res.string.wardrobe_log_wear_success)
    LaunchedEffect(viewModel.logWearSuccess) {
        viewModel.logWearSuccess.collect {
            snackbarHostState.showSnackbar(logWearSuccessMessage)
        }
    }

    var activePicker by rememberSaveable { mutableStateOf<AttributePicker?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showStatusDialog by rememberSaveable { mutableStateOf(false) }

    if (showStatusDialog) {
        StatusDialog(
            current = (uiState as? ClothingDetailUiState.Success)?.item?.item?.status,
            onPick = { status ->
                viewModel.updateStatus(status)
                showStatusDialog = false
            },
            onDismiss = { showStatusDialog = false },
        )
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = stringResource(Res.string.wardrobe_delete_item_title),
            text = stringResource(Res.string.wardrobe_delete_item_confirmation),
            confirmText = stringResource(Res.string.wardrobe_delete),
            onConfirm = {
                showDeleteDialog = false
                deleting = true
                viewModel.deleteItem(onBack)
            },
            onDismiss = { showDeleteDialog = false },
        )
    }

    val detail = (uiState as? ClothingDetailUiState.Success)?.item
    var nameCutShort by rememberSaveable { mutableStateOf(false) }
    SubPageScaffold(
        title = {
            Text(
                detail?.item?.name.orEmpty(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { nameCutShort = it.hasVisualOverflow },
            )
        },
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            if (detail != null) {
                PieceActions(
                    isFavorite = detail.item.isFavorite == 1,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onEdit = { onEdit(detail.item.id) },
                    onRedetectColors = if (detail.item.imagePath != null) viewModel::onRedetectColors else null,
                    isRedetecting = redetectState == RedetectState.Measuring,
                    onDelete = { showDeleteDialog = true },
                )
            }
        },
    ) { padding ->
        when (val state = uiState) {
            is ClothingDetailUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is ClothingDetailUiState.Error -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                // A piece that was just deleted can't be read either, for the moment until the page closes.
                if (!deleting) Text(stringResource(Res.string.wardrobe_error_load_failed))
            }

            is ClothingDetailUiState.Success -> ClothingDetailContent(
                detail = state.item,
                sizeSystems = state.sizeSystems,
                wearHistory = state.wearHistory,
                image = viewModel.resolveImagePath(state.item.item.imagePath),
                isRedetecting = redetectState == RedetectState.Measuring,
                onToggleWash = viewModel::toggleWashStatus,
                onLogWear = viewModel::logWearToday,
                onPickStatus = { showStatusDialog = true },
                onPick = { activePicker = it },
                onEdit = { onEdit(state.item.item.id) },
                onOpenDay = onNavigateToJournal,
                onShowAllWears = { onShowAllWears(state.item.item.id) },
                modifier = Modifier.padding(padding),
                nameCutShort = nameCutShort,
                debugCard = {
                    if (viewModel.showDebugCard) SemanticDebugCard(state.item.item.semanticDescription, state.item.item.imageCaption)
                },
            )
        }
    }

    // Re-detect colors preview sheet — driven by the ViewModel's redetectState
    (redetectState as? RedetectState.Preview)?.let { preview ->
        RedetectColorsSheet(
            current = preview.current,
            proposed = preview.proposed,
            onApply = viewModel::onApplyRedetect,
            onCancel = viewModel::onCancelRedetect,
        )
    }

    // Attribute picker sheet — driven by activePicker state
    activePicker?.let { picker ->
        val successState = uiState as? ClothingDetailUiState.Success
        val successItem = successState?.item
        val title = stringResource(
            when (picker) {
                AttributePicker.SEASONS -> Res.string.wardrobe_seasons
                AttributePicker.OCCASIONS -> Res.string.wardrobe_occasions
                AttributePicker.COLORS -> Res.string.wardrobe_colors
                AttributePicker.MATERIALS -> Res.string.wardrobe_materials
                AttributePicker.PATTERNS -> Res.string.wardrobe_patterns
            },
        )
        val items = when (picker) {
            AttributePicker.SEASONS -> successState?.seasons.orEmpty().map { MultiSelectItem(it.id, it.name, it, icon = IconMapper.getIconResource(it.icon)) }

            AttributePicker.OCCASIONS -> successState?.occasions.orEmpty().map {
                MultiSelectItem(it.id, it.name, it, icon = IconMapper.getIconResource(it.icon))
            }

            AttributePicker.COLORS -> successState?.colors.orEmpty().map { MultiSelectItem(it.id, it.name, it, colorHex = it.hex) }

            AttributePicker.MATERIALS -> successState?.materials.orEmpty().map { MultiSelectItem(it.id, it.name, it) }

            AttributePicker.PATTERNS -> successState?.patterns.orEmpty().map { MultiSelectItem(it.id, it.name, it, icon = IconMapper.getIconResource(it.icon)) }
        }
        val selectedIds = when (picker) {
            AttributePicker.SEASONS -> successItem?.seasons?.map { it.id }?.toSet()
            AttributePicker.OCCASIONS -> successItem?.occasions?.map { it.id }?.toSet()
            AttributePicker.COLORS -> successItem?.colors?.map { it.id }?.toSet()
            AttributePicker.MATERIALS -> successItem?.materials?.map { it.id }?.toSet()
            AttributePicker.PATTERNS -> successItem?.patterns?.map { it.id }?.toSet()
        } ?: emptySet()

        MultiSelectSheet(
            title = title,
            items = items,
            selectedIds = selectedIds,
            onDismiss = { activePicker = null },
            onConfirm = { selected ->
                when (picker) {
                    AttributePicker.SEASONS -> viewModel.updateSeasons(selected)
                    AttributePicker.OCCASIONS -> viewModel.updateOccasions(selected)
                    AttributePicker.COLORS -> viewModel.updateColors(selected)
                    AttributePicker.MATERIALS -> viewModel.updateMaterials(selected)
                    AttributePicker.PATTERNS -> viewModel.updatePatterns(selected)
                }
                activePicker = null
            },
        )
    }
}

/** The heart, the pencil, and a ⋮ menu; [onRedetectColors] is null when there is no photo to measure. */
@Composable
internal fun PieceActions(
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onRedetectColors: (() -> Unit)?,
    onDelete: () -> Unit,
    isRedetecting: Boolean = false,
) {
    var showMenu by remember { mutableStateOf(false) }
    IconToggleButton(checked = isFavorite, onCheckedChange = { onToggleFavorite() }) {
        Icon(
            painterResource(if (isFavorite) CoreRes.drawable.ic_symbol_favorite_filled else CoreRes.drawable.ic_symbol_favorite),
            contentDescription = stringResource(Res.string.wardrobe_favorite),
        )
    }
    IconButton(onClick = onEdit) { Icon(AppIcons.Edit, contentDescription = stringResource(Res.string.wardrobe_edit)) }
    Box {
        IconButton(onClick = { showMenu = true }) { Icon(AppIcons.More, contentDescription = stringResource(Res.string.wardrobe_more)) }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            if (onRedetectColors != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.wardrobe_redetect_colors)) },
                    enabled = !isRedetecting,
                    onClick = {
                        showMenu = false
                        onRedetectColors()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.wardrobe_delete)) },
                onClick = {
                    showMenu = false
                    onDelete()
                },
            )
        }
    }
}

/** In the closet, or sold, donated or lost: one of them, saved with a tap. */
@Composable
private fun StatusDialog(current: ClothingStatus?, onPick: (ClothingStatus) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.wardrobe_change_status)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                for (status in ClothingStatus.entries) {
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = status == current, role = Role.RadioButton, onClick = { onPick(status) })
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
                    ) {
                        RadioButton(selected = status == current, onClick = null)
                        Text(status.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.wardrobe_cancel)) } },
    )
}
