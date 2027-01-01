package com.closet.features.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.closet.core.data.model.CategoryEntity
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ColorEntity
import com.closet.core.data.model.OccasionEntity
import com.closet.core.data.model.SeasonEntity
import com.closet.core.data.model.SizeSystemEntity
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_check
import com.closet.core.ui.resources.ic_symbol_favorite
import com.closet.core.ui.resources.ic_symbol_favorite_filled
import com.closet.core.ui.resources.ic_symbol_filter_list
import com.closet.core.ui.resources.ic_symbol_image
import com.closet.core.ui.resources.ic_symbol_push_pin
import com.closet.core.ui.resources.ic_symbol_settings
import com.closet.core.ui.resources.ic_symbol_sort
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_add_piece
import com.closet.features.wardrobe.resources.wardrobe_all_items
import com.closet.features.wardrobe.resources.wardrobe_cd_open_filters
import com.closet.features.wardrobe.resources.wardrobe_cd_open_settings
import com.closet.features.wardrobe.resources.wardrobe_cd_sort
import com.closet.features.wardrobe.resources.wardrobe_empty_closet
import com.closet.features.wardrobe.resources.wardrobe_filter_clear_filters
import com.closet.features.wardrobe.resources.wardrobe_filter_empty_results
import com.closet.features.wardrobe.resources.wardrobe_filter_favorites
import com.closet.features.wardrobe.resources.wardrobe_filter_show_archived
import com.closet.features.wardrobe.resources.wardrobe_my_closet
import com.closet.features.wardrobe.resources.wardrobe_pin_category
import com.closet.features.wardrobe.resources.wardrobe_sort_least_worn
import com.closet.features.wardrobe.resources.wardrobe_sort_most_worn
import com.closet.features.wardrobe.resources.wardrobe_sort_name_az
import com.closet.features.wardrobe.resources.wardrobe_sort_name_za
import com.closet.features.wardrobe.resources.wardrobe_sort_newest
import com.closet.features.wardrobe.resources.wardrobe_sort_oldest
import com.closet.features.wardrobe.resources.wardrobe_worn_times
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.icons.AppIcons
import shared.ui.navigation.OnTabTappedAgain
import shared.ui.theme.Spacing

private class IdentityKey(val target: Any?) {
    override fun equals(other: Any?): Boolean = other is IdentityKey && this.target === other.target
    override fun hashCode(): Int = target?.hashCode() ?: 0
}

/**
 * The main screen for browsing the wardrobe (Closet).
 * Displays a grid of clothing items with their wear counts.
 *
 * @param modifier The [Modifier] to be applied to the screen.
 * @param onAddItemClick Callback invoked when the add button is tapped.
 * @param onItemClick Callback invoked when a clothing item is tapped, passing its ID.
 * @param viewModel The [ClosetViewModel] providing state for this screen.
 */
@Composable
fun ClosetScreen(
    onAddItemClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialCategoryId: Long? = null,
    initialCategoryRequestIdentity: Any? = initialCategoryId,
    onItemClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit,
    viewModel: ClosetViewModel = koinViewModel(),
) {
    LaunchedEffect(IdentityKey(initialCategoryRequestIdentity), initialCategoryId) {
        viewModel.consumeInitialCategoryRequest(initialCategoryId, initialCategoryRequestIdentity)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ClosetContent(
        items = uiState.items,
        categories = uiState.categories,
        selectedCategoryId = uiState.selectedCategoryId,
        favoritesOnly = uiState.favoritesOnly,
        showArchived = uiState.showArchived,
        sortOrder = uiState.sortOrder,
        colors = uiState.colors,
        seasons = uiState.seasons,
        occasions = uiState.occasions,
        sizeSystems = uiState.sizeSystems,
        selectedColorIds = uiState.selectedColorIds,
        selectedSeasonIds = uiState.selectedSeasonIds,
        selectedOccasionIds = uiState.selectedOccasionIds,
        selectedSizeSystemIds = uiState.selectedSizeSystemIds,
        activeFilterCount = uiState.activeFilterCount,
        hiddenArchivedCount = uiState.hiddenArchivedCount,
        onCategorySelect = viewModel::selectCategory,
        onToggleFavorites = viewModel::toggleFavoritesOnly,
        onToggleShowArchived = viewModel::toggleShowArchived,
        onSortOrderSelected = viewModel::setSortOrder,
        onToggleColor = viewModel::toggleColorFilter,
        onToggleSeason = viewModel::toggleSeasonFilter,
        onToggleOccasion = viewModel::toggleOccasionFilter,
        onToggleSizeSystem = viewModel::toggleSizeSystemFilter,
        onClearAdvancedFilters = viewModel::clearAdvancedFilters,
        onClearAllFilters = viewModel::clearAllFilters,
        resolveImagePath = viewModel::resolveImagePath,
        onPinCategory = viewModel::pinCategoryShortcut,
        onAddItemClick = onAddItemClick,
        onItemClick = onItemClick,
        onSettingsClick = onSettingsClick,
        modifier = modifier,
    )
}

/**
 * Content of the Closet screen, decoupled from ViewModel for previews.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClosetContent(
    items: List<ClothingItemDetail>,
    categories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    favoritesOnly: Boolean,
    showArchived: Boolean,
    sortOrder: SortOrder,
    colors: List<ColorEntity>,
    seasons: List<SeasonEntity>,
    occasions: List<OccasionEntity>,
    sizeSystems: List<SizeSystemEntity>,
    selectedColorIds: Set<Long>,
    selectedSeasonIds: Set<Long>,
    selectedOccasionIds: Set<Long>,
    selectedSizeSystemIds: Set<Long>,
    activeFilterCount: Int,
    hiddenArchivedCount: Int = 0,
    onCategorySelect: (Long?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleShowArchived: () -> Unit,
    onSortOrderSelected: (SortOrder) -> Unit,
    onToggleColor: (Long) -> Unit,
    onToggleSeason: (Long) -> Unit,
    onToggleOccasion: (Long) -> Unit,
    onToggleSizeSystem: (Long) -> Unit,
    onClearAdvancedFilters: () -> Unit,
    onClearAllFilters: () -> Unit,
    resolveImagePath: (String?) -> String?,
    onPinCategory: (Long, String) -> Unit = { _, _ -> },
    onAddItemClick: () -> Unit,
    onItemClick: (Long) -> Unit,
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showFilterPanel by rememberSaveable { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val categoryRow = rememberLazyListState()
    OnTabTappedAgain {
        onClearAllFilters()
        categoryRow.requestScrollToItem(0)
        gridState.animateScrollToItem(0)
    }

    val sortAndFilterKey = remember(
        sortOrder,
        selectedCategoryId,
        favoritesOnly,
        showArchived,
        selectedColorIds,
        selectedSeasonIds,
        selectedOccasionIds,
        selectedSizeSystemIds,
    ) {
        buildString {
            append(sortOrder.name).append('|')
            append(selectedCategoryId ?: "all").append('|')
            append(favoritesOnly).append('|')
            append(showArchived).append('|')
            append(selectedColorIds.sorted().joinToString(",")).append('|')
            append(selectedSeasonIds.sorted().joinToString(",")).append('|')
            append(selectedOccasionIds.sorted().joinToString(",")).append('|')
            append(selectedSizeSystemIds.sorted().joinToString(","))
        }
    }
    var lastSortAndFilterKey by rememberSaveable { mutableStateOf(sortAndFilterKey) }
    LaunchedEffect(sortAndFilterKey) {
        if (lastSortAndFilterKey != sortAndFilterKey) {
            lastSortAndFilterKey = sortAndFilterKey
            gridState.scrollToItem(0)
        }
    }

    if (showFilterPanel) {
        FilterPanel(
            colors = colors,
            seasons = seasons,
            occasions = occasions,
            sizeSystems = sizeSystems,
            selectedColorIds = selectedColorIds,
            selectedSeasonIds = selectedSeasonIds,
            selectedOccasionIds = selectedOccasionIds,
            selectedSizeSystemIds = selectedSizeSystemIds,
            showArchived = showArchived,
            onToggleColor = onToggleColor,
            onToggleSeason = onToggleSeason,
            onToggleOccasion = onToggleOccasion,
            onToggleSizeSystem = onToggleSizeSystem,
            onToggleShowArchived = onToggleShowArchived,
            onClearAll = onClearAdvancedFilters,
            onDismiss = { showFilterPanel = false },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(Res.string.wardrobe_my_closet),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                actions = {
                    IconButton(onClick = { showFilterPanel = true }) {
                        BadgedBox(
                            badge = {
                                if (activeFilterCount > 0) {
                                    Badge { Text(activeFilterCount.toString()) }
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(CoreRes.drawable.ic_symbol_filter_list),
                                contentDescription = stringResource(Res.string.wardrobe_cd_open_filters),
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                painter = painterResource(CoreRes.drawable.ic_symbol_sort),
                                contentDescription = stringResource(Res.string.wardrobe_cd_sort),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    modifier = Modifier.semantics { selected = order == sortOrder },
                                    text = {
                                        Text(
                                            stringResource(
                                                when (order) {
                                                    SortOrder.NEWEST -> Res.string.wardrobe_sort_newest
                                                    SortOrder.OLDEST -> Res.string.wardrobe_sort_oldest
                                                    SortOrder.NAME_AZ -> Res.string.wardrobe_sort_name_az
                                                    SortOrder.NAME_ZA -> Res.string.wardrobe_sort_name_za
                                                    SortOrder.MOST_WORN -> Res.string.wardrobe_sort_most_worn
                                                    SortOrder.LEAST_WORN -> Res.string.wardrobe_sort_least_worn
                                                },
                                            ),
                                        )
                                    },
                                    onClick = {
                                        onSortOrderSelected(order)
                                        showSortMenu = false
                                    },
                                    trailingIcon = if (order == sortOrder) {
                                        { Icon(painterResource(CoreRes.drawable.ic_symbol_check), contentDescription = null) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            painter = painterResource(CoreRes.drawable.ic_symbol_settings),
                            contentDescription = stringResource(Res.string.wardrobe_cd_open_settings),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddItemClick,
                text = { Text(stringResource(Res.string.wardrobe_add_piece)) },
                icon = { Icon(AppIcons.Add, contentDescription = null) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            CategoryFilterRow(
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                favoritesOnly = favoritesOnly,
                onCategorySelect = onCategorySelect,
                onToggleFavorites = onToggleFavorites,
                onPinCategory = onPinCategory,
                rowState = categoryRow,
            )

            val isFiltered = activeFilterCount > 0 || selectedCategoryId != null
            when {
                items.isNotEmpty() -> ClosetGrid(
                    items = items,
                    onItemClick = onItemClick,
                    resolveImagePath = resolveImagePath,
                    gridState = gridState,
                    modifier = Modifier.weight(1f),
                )

                isFiltered -> FilteredEmptyMessage(
                    hiddenArchivedCount = hiddenArchivedCount,
                    onShowArchived = onToggleShowArchived,
                    onClearFilters = onClearAllFilters,
                    modifier = Modifier.weight(1f),
                )

                else -> EmptyClosetMessage(
                    hiddenArchivedCount = hiddenArchivedCount,
                    onShowArchived = onToggleShowArchived,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * The chips above the grid: All, Favorites (a switch of its own, beside any category), then the
 * categories. The chosen category has a pin beside it that puts it on the home screen.
 */
@Composable
private fun CategoryFilterRow(
    categories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    favoritesOnly: Boolean,
    onCategorySelect: (Long?) -> Unit,
    onToggleFavorites: () -> Unit,
    onPinCategory: (Long, String) -> Unit,
    rowState: LazyListState,
    modifier: Modifier = Modifier,
) {
    // The pin comes after the chosen chip, where it can land past the edge of the screen.
    LaunchedEffect(selectedCategoryId, categories) {
        val index = categories.indexOfFirst { it.id == selectedCategoryId }
        if (index < 0) return@LaunchedEffect
        withFrameNanos { }
        val info = rowState.layoutInfo
        val chip = info.visibleItemsInfo.firstOrNull { it.key == selectedCategoryId }
        // All and Favorites come first.
        if (chip == null || chip.offset + chip.size > info.viewportEndOffset) rowState.animateScrollToItem(index + 2)
    }
    LazyRow(
        state = rowState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
    ) {
        item(key = "all") {
            FilterChip(
                selected = selectedCategoryId == null,
                onClick = { onCategorySelect(null) },
                label = { Text(stringResource(Res.string.wardrobe_all_items)) },
            )
        }
        item(key = "favorites") {
            FilterChip(
                selected = favoritesOnly,
                onClick = onToggleFavorites,
                label = { Text(stringResource(Res.string.wardrobe_filter_favorites)) },
                leadingIcon = {
                    Icon(
                        painterResource(if (favoritesOnly) CoreRes.drawable.ic_symbol_favorite_filled else CoreRes.drawable.ic_symbol_favorite),
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                },
            )
        }
        items(categories, key = { it.id }) { category ->
            val selected = selectedCategoryId == category.id
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = selected, onClick = { onCategorySelect(category.id) }, label = { Text(category.name) })
                if (selected) {
                    IconButton(onClick = { onPinCategory(category.id, category.name) }) {
                        Icon(
                            painterResource(CoreRes.drawable.ic_symbol_push_pin),
                            contentDescription = stringResource(Res.string.wardrobe_pin_category, category.name),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The pieces, two in a row. */
@Composable
private fun ClosetGrid(
    items: List<ClothingItemDetail>,
    onItemClick: (Long) -> Unit,
    resolveImagePath: (String?) -> String?,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        // Room at the end for the add button, so it never covers the last piece.
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = Spacing.item, bottom = 88.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.screen),
        modifier = modifier.fillMaxSize(),
    ) {
        items(items, key = { it.item.id }) { detail ->
            ClosetPiece(detail, resolveImagePath(detail.item.imagePath), onClick = { onItemClick(detail.item.id) })
        }
    }
}

/** A piece in the grid: its photo, and under it the name and how often it was worn. */
@Composable
private fun ClosetPiece(detail: ClothingItemDetail, image: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                AsyncImage(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(painterResource(CoreRes.drawable.ic_symbol_image), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            detail.item.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Spacing.item),
        )
        Text(
            pluralStringResource(Res.plurals.wardrobe_worn_times, detail.wearCount, detail.wearCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Message displayed when the wardrobe contains no items.
 *
 * If [hiddenArchivedCount] > 0, a "Show archived" button is shown so the user can reveal
 * items that were hidden by the Active-only default filter.
 */
@Composable
private fun EmptyClosetMessage(
    hiddenArchivedCount: Int = 0,
    onShowArchived: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.wardrobe_empty_closet))
            if (hiddenArchivedCount > 0) {
                TextButton(onClick = onShowArchived) {
                    Text(stringResource(Res.string.wardrobe_filter_show_archived))
                }
            }
        }
    }
}

/**
 * Empty state shown when filters are active but no items match.
 * Offers to clear the filters, and to show the archived pieces that do match, if there are any.
 */
@Composable
private fun FilteredEmptyMessage(
    hiddenArchivedCount: Int,
    onShowArchived: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(Res.string.wardrobe_filter_empty_results),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hiddenArchivedCount > 0) {
                TextButton(onClick = onShowArchived) { Text(stringResource(Res.string.wardrobe_filter_show_archived)) }
            }
            TextButton(onClick = onClearFilters) {
                Text(stringResource(Res.string.wardrobe_filter_clear_filters))
            }
        }
    }
}
