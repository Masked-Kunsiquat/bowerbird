package com.closet.features.stats

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.dao.CostPerWearItem
import com.closet.core.data.dao.StatItem
import com.closet.core.ui.components.ItemRow
import com.closet.features.stats.resources.Res
import com.closet.features.stats.resources.stats_never_worn_empty
import com.closet.features.stats.resources.stats_no_cost_per_wear
import com.closet.features.stats.resources.stats_period_this_year_full
import com.closet.features.stats.resources.stats_section_cost_per_wear
import com.closet.features.stats.resources.stats_section_never_worn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.EmptyState
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

/** Every priced and worn item, cheapest per wear first, for the [period] Stats showed. */
@Composable
internal fun CostPerWearScreen(
    period: StatPeriod,
    onBack: () -> Unit,
    onItemClick: (Long) -> Unit,
    viewModel: StatsViewModel = koinViewModel(),
) {
    LaunchedEffect(period) { viewModel.selectPeriod(period) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CostPerWearList(
        // This page's own view model starts on all time: wait for the period that was asked for.
        items = uiState.costPerWear.takeIf { uiState.loaded && uiState.selectedPeriod == period },
        period = period,
        resolveImagePath = viewModel::resolveImagePath,
        onBack = onBack,
        onItemClick = onItemClick,
    )
}

/** [items] is null until they are read. */
@Composable
internal fun CostPerWearList(
    items: List<CostPerWearItem>?,
    period: StatPeriod,
    resolveImagePath: (String?) -> String?,
    onBack: () -> Unit,
    onItemClick: (Long) -> Unit,
) {
    ItemListPage(stringResource(Res.string.stats_section_cost_per_wear), items, stringResource(Res.string.stats_no_cost_per_wear), onBack, { it.id }, {
        // "Year" is enough between the other choices, not as a line of its own.
        val label = if (period == StatPeriod.THIS_YEAR) stringResource(Res.string.stats_period_this_year_full) else period.label
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }) { item ->
        ItemRow(item.name, resolveImagePath(item.imagePath), onClick = { onItemClick(item.id) }, end = formatCurrency(item.costPerWear))
    }
}

/** Every item that was never worn, by name. */
@Composable
internal fun NeverWornScreen(
    onBack: () -> Unit,
    onItemClick: (Long) -> Unit,
    viewModel: StatsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NeverWornList(uiState.neverWorn.takeIf { uiState.loaded }, viewModel::resolveImagePath, onBack, onItemClick)
}

/** [items] is null until they are read. */
@Composable
internal fun NeverWornList(
    items: List<StatItem>?,
    resolveImagePath: (String?) -> String?,
    onBack: () -> Unit,
    onItemClick: (Long) -> Unit,
) {
    ItemListPage(stringResource(Res.string.stats_section_never_worn), items, stringResource(Res.string.stats_never_worn_empty), onBack, { it.id }) { item ->
        ItemRow(item.name, resolveImagePath(item.imagePath), onClick = { onItemClick(item.id) })
    }
}

/** A sub-page that is one lazy list of [items] under an optional [header], or [emptyText]. */
@Composable
private fun <T> ItemListPage(
    title: String,
    items: List<T>?,
    emptyText: String,
    onBack: () -> Unit,
    key: (T) -> Any,
    header: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    SubPageScaffold(title, onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
        ) {
            if (items == null) return@LazyColumn
            header?.let { item { it() } }
            if (items.isEmpty()) {
                item { EmptyState(emptyText) }
                return@LazyColumn
            }
            items(items, key = key) { row(it) }
        }
    }
}
