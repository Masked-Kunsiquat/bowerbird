package com.closet.features.outfits

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.model.OutfitWithItems
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_chevron_right
import com.closet.core.ui.resources.ic_symbol_delete
import com.closet.core.ui.resources.ic_symbol_edit
import com.closet.core.ui.resources.ic_symbol_more_vert
import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.outfits_actions_confirm_delete
import com.closet.features.outfits.resources.outfits_actions_delete
import com.closet.features.outfits.resources.outfits_actions_delete_confirm_message
import com.closet.features.outfits.resources.outfits_actions_delete_confirm_title
import com.closet.features.outfits.resources.outfits_actions_edit
import com.closet.features.outfits.resources.outfits_actions_open
import com.closet.features.outfits.resources.outfits_add_outfit
import com.closet.features.outfits.resources.outfits_delete_error
import com.closet.features.outfits.resources.outfits_delete_success
import com.closet.features.outfits.resources.outfits_gallery_empty
import com.closet.features.outfits.resources.outfits_gallery_piece_count
import com.closet.features.outfits.resources.outfits_gallery_title
import com.closet.features.outfits.resources.outfits_gallery_untitled
import com.closet.features.outfits.resources.outfits_suggest_body
import com.closet.features.outfits.resources.outfits_suggest_title
import com.closet.features.outfits.resources.outfits_wear_error
import com.closet.features.outfits.resources.outfits_wear_named
import com.closet.features.outfits.resources.outfits_wear_success
import com.closet.features.outfits.resources.outfits_wear_today
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.AddFab
import shared.ui.components.ConfirmDialog
import shared.ui.components.EmptyState
import shared.ui.navigation.OnTabTappedAgain
import shared.ui.theme.Spacing

@Composable
fun OutfitsScreen(
    onCreateOutfit: () -> Unit,
    onEditOutfit: (Long) -> Unit,
    onGetSuggestions: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OutfitsViewModel = koinViewModel(),
) {
    val outfits by viewModel.outfits.collectAsStateWithLifecycle()
    val wearingOutfitId by viewModel.wearingOutfitId.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val wearSuccess = stringResource(Res.string.outfits_wear_success)
    val wearError = stringResource(Res.string.outfits_wear_error)
    val deleteSuccess = stringResource(Res.string.outfits_delete_success)
    val deleteError = stringResource(Res.string.outfits_delete_error)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                OutfitsEvent.WearSuccess -> snackbarHostState.showSnackbar(wearSuccess)
                OutfitsEvent.WearError -> snackbarHostState.showSnackbar(wearError)
                OutfitsEvent.DeleteSuccess -> snackbarHostState.showSnackbar(deleteSuccess)
                OutfitsEvent.DeleteError -> snackbarHostState.showSnackbar(deleteError)
            }
        }
    }

    OutfitsContent(
        outfits = outfits,
        wearingOutfitId = wearingOutfitId,
        resolveImagePath = viewModel::resolveImagePath,
        onCreateOutfit = onCreateOutfit,
        onEditOutfit = onEditOutfit,
        onGetSuggestions = onGetSuggestions,
        onWearOutfit = viewModel::wearOutfit,
        onDeleteOutfit = viewModel::deleteOutfit,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OutfitsContent(
    outfits: List<OutfitWithItems>,
    wearingOutfitId: Long?,
    resolveImagePath: (String?) -> String?,
    onCreateOutfit: () -> Unit,
    onEditOutfit: (Long) -> Unit,
    onGetSuggestions: () -> Unit,
    onWearOutfit: (Long) -> Unit,
    onDeleteOutfit: (Long) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    var selectedForMenu by remember { mutableStateOf<OutfitWithItems?>(null) }
    var outfitToDelete by remember { mutableStateOf<OutfitWithItems?>(null) }
    val grid = rememberLazyGridState()
    OnTabTappedAgain {
        grid.animateScrollToItem(0)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(Res.string.outfits_gallery_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                },
            )
        },
        floatingActionButton = {
            AddFab(
                onClick = onCreateOutfit,
                text = stringResource(Res.string.outfits_add_outfit),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyVerticalGrid(
            state = grid,
            // Large text needs the whole width: in half of it, "Wear today" would break inside a word.
            columns = GridCells.Adaptive(minSize = if (LocalDensity.current.fontScale < 1.5f) 150.dp else 300.dp),
            contentPadding = PaddingValues(
                start = Spacing.screen,
                end = Spacing.screen,
                top = padding.calculateTopPadding() + Spacing.item,
                // Room to scroll the last row out from under the button.
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "suggestions", span = { GridItemSpan(maxLineSpan) }) { SuggestionsCard(onGetSuggestions) }
            if (outfits.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(stringResource(Res.string.outfits_gallery_empty), Modifier.padding(vertical = Spacing.screen))
                }
            }
            items(outfits, key = { it.outfit.id }) { outfitWithItems ->
                OutfitGridCell(
                    outfitWithItems = outfitWithItems,
                    resolveImagePath = resolveImagePath,
                    isWearing = wearingOutfitId == outfitWithItems.outfit.id,
                    wearEnabled = wearingOutfitId == null,
                    onWear = { onWearOutfit(outfitWithItems.outfit.id) },
                    onOpen = { selectedForMenu = outfitWithItems },
                )
            }
        }
    }

    // Outfit actions bottom sheet
    selectedForMenu?.let { outfit ->
        ModalBottomSheet(onDismissRequest = { selectedForMenu = null }) {
            OutfitActionsSheetContent(
                outfitName = outfit.outfit.name,
                onEdit = {
                    selectedForMenu = null
                    onEditOutfit(outfit.outfit.id)
                },
                onDelete = {
                    outfitToDelete = outfit
                    selectedForMenu = null
                },
            )
        }
    }

    // Delete confirmation dialog
    outfitToDelete?.let { outfit ->
        ConfirmDialog(
            title = stringResource(Res.string.outfits_actions_delete_confirm_title),
            text = stringResource(Res.string.outfits_actions_delete_confirm_message),
            confirmText = stringResource(Res.string.outfits_actions_confirm_delete),
            onConfirm = {
                onDeleteOutfit(outfit.outfit.id)
                outfitToDelete = null
            },
            onDismiss = { outfitToDelete = null },
        )
    }
}

@Composable
private fun OutfitActionsSheetContent(
    outfitName: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        outfitName?.let { name ->
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            HorizontalDivider()
        }
        ListItem(
            headlineContent = { Text(stringResource(Res.string.outfits_actions_edit)) },
            leadingContent = {
                Icon(painterResource(CoreRes.drawable.ic_symbol_edit), contentDescription = null)
            },
            modifier = Modifier.clickable(onClick = onEdit),
        )
        ListItem(
            headlineContent = {
                Text(
                    text = stringResource(Res.string.outfits_actions_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            },
            leadingContent = {
                Icon(
                    painterResource(CoreRes.drawable.ic_symbol_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            modifier = Modifier.clickable(onClick = onDelete),
        )
        Spacer(Modifier.height(16.dp))
    }
}

/** The way to the suggestions, above the outfits. */
@Composable
private fun SuggestionsCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.item),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.outfits_suggest_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(Res.string.outfits_suggest_body), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(painterResource(CoreRes.drawable.ic_symbol_chevron_right), contentDescription = null)
        }
    }
}

@Composable
private fun OutfitGridCell(
    outfitWithItems: OutfitWithItems,
    resolveImagePath: (String?) -> String?,
    isWearing: Boolean,
    wearEnabled: Boolean,
    onWear: () -> Unit,
    onOpen: () -> Unit,
) {
    val name = outfitWithItems.outfit.name ?: stringResource(Res.string.outfits_gallery_untitled)
    val wear = stringResource(Res.string.outfits_wear_named, name)
    val count = outfitWithItems.items.size
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutfitPreview(
            items = outfitWithItems.items,
            resolveImagePath = resolveImagePath,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = Spacing.tight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    pluralStringResource(Res.plurals.outfits_gallery_piece_count, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpen) {
                Icon(
                    painter = painterResource(CoreRes.drawable.ic_symbol_more_vert),
                    contentDescription = stringResource(Res.string.outfits_actions_open, name),
                )
            }
        }
        OutlinedButton(
            onClick = onWear,
            enabled = wearEnabled,
            contentPadding = PaddingValues(Spacing.item),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = Spacing.item)
                .semantics { contentDescription = wear },
        ) {
            if (isWearing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(Res.string.outfits_wear_today), textAlign = TextAlign.Center)
            }
        }
    }
}
