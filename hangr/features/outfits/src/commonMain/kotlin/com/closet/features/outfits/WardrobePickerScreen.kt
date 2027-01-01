package com.closet.features.outfits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.ui.components.PieceTile
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_check
import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.outfits_picker_add
import com.closet.features.outfits.resources.outfits_picker_all_categories
import com.closet.features.outfits.resources.outfits_picker_all_seasons
import com.closet.features.outfits.resources.outfits_picker_empty
import com.closet.features.outfits.resources.outfits_picker_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.PinnedSaveBar
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

/**
 * Full-screen wardrobe picker for selecting items to add to an outfit.
 * Navigates back with the selected item IDs via [onConfirm].
 */
@Composable
fun WardrobePickerScreen(
    onBack: () -> Unit,
    onConfirm: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WardrobePickerViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    WardrobePickerContent(
        uiState = uiState,
        resolveImagePath = viewModel::resolveImagePath,
        onCategorySelect = viewModel::selectCategory,
        onSeasonSelect = viewModel::selectSeason,
        onToggleItem = viewModel::toggleItem,
        onBack = onBack,
        onConfirm = { onConfirm(uiState.selectedItemIds.toList()) },
        modifier = modifier,
    )
}

@Composable
internal fun WardrobePickerContent(
    uiState: WardrobePickerUiState,
    resolveImagePath: (String?) -> String?,
    onCategorySelect: (Long?) -> Unit,
    onSeasonSelect: (Long?) -> Unit,
    onToggleItem: (Long) -> Unit,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = uiState.selectedItemIds.size
    SubPageScaffold(
        title = stringResource(Res.string.outfits_picker_title),
        onBack = onBack,
        modifier = modifier,
        bottomBar = {
            PinnedSaveBar(
                saveText = if (count == 0) {
                    stringResource(Res.string.outfits_picker_title)
                } else {
                    pluralStringResource(Res.plurals.outfits_picker_add, count, count)
                },
                enabled = count > 0,
                onSave = onConfirm,
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            FilterRow(
                all = stringResource(Res.string.outfits_picker_all_categories),
                options = uiState.categories.map { it.id to it.name },
                selectedId = uiState.selectedCategoryId,
                onSelect = onCategorySelect,
            )
            FilterRow(
                all = stringResource(Res.string.outfits_picker_all_seasons),
                options = uiState.seasons.map { it.id to it.name },
                selectedId = uiState.selectedSeasonId,
                onSelect = onSeasonSelect,
            )
            if (uiState.items.isEmpty() && !uiState.isLoading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.outfits_picker_empty))
                }
            } else {
                // Another filter starts at the top.
                key(uiState.selectedCategoryId, uiState.selectedSeasonId) {
                    PickerGrid(uiState.items, uiState.selectedItemIds, resolveImagePath, onToggleItem, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FilterRow(all: String, options: List<Pair<Long, String>>, selectedId: Long?, onSelect: (Long?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
    ) {
        items(listOf(null to all) + options, key = { (id, _) -> id ?: "all" }) { (id, name) ->
            FilterChip(selected = id == selectedId, onClick = { onSelect(id) }, label = { Text(name) })
        }
    }
}

@Composable
private fun PickerGrid(
    items: List<ClothingItemDetail>,
    selectedItemIds: Set<Long>,
    resolveImagePath: (String?) -> String?,
    onToggleItem: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = PieceColumns,
        contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.item),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(items, key = { it.item.id }) { piece ->
            PickablePiece(
                name = piece.item.name,
                image = resolveImagePath(piece.item.imagePath),
                picked = piece.item.id in selectedItemIds,
                onToggle = { onToggleItem(piece.item.id) },
            )
        }
    }
}

/** A picked piece has an outline and a check mark on a solid circle, so that it stands out on any photo. */
@Composable
private fun PickablePiece(name: String, image: String?, picked: Boolean, onToggle: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    PieceTile(name, image, Modifier.clip(shape).toggleable(picked, role = Role.Checkbox, onValueChange = { onToggle() })) {
        if (picked) {
            Box(Modifier.matchParentSize().border(3.dp, MaterialTheme.colorScheme.primary, shape))
            Box(
                Modifier.align(Alignment.TopEnd).padding(Spacing.item).size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(CoreRes.drawable.ic_symbol_check),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}
