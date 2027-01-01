package com.closet.features.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.features.stats.resources.Res
import com.closet.features.stats.resources.stats_empty_no_items
import com.closet.features.stats.resources.stats_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.EmptyState
import shared.ui.navigation.OnTabTappedAgain
import shared.ui.theme.Spacing

/**
 * Stats tab: wardrobe analytics and wear history.
 *
 * Collects [StatsUiState] from [StatsViewModel] and delegates all rendering to [StatsContent].
 *
 * @param onItemClick Called with an item ID when the user taps a clothing item.
 * @param onShowCostPerWear Opens the full cost-per-wear list, for the period shown.
 * @param onShowNeverWorn Opens the list of never-worn items.
 * @param viewModel Koin-provided [StatsViewModel]; override in tests.
 */
@Composable
fun StatsScreen(
    onItemClick: (Long) -> Unit = {},
    onShowCostPerWear: (StatPeriod) -> Unit = {},
    onShowNeverWorn: () -> Unit = {},
    viewModel: StatsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    StatsContent(
        uiState = uiState,
        resolveImagePath = viewModel::resolveImagePath,
        onSelectPeriod = viewModel::selectPeriod,
        onItemClick = onItemClick,
        onShowCostPerWear = { onShowCostPerWear(uiState.selectedPeriod) },
        onShowNeverWorn = onShowNeverWorn,
    )
}

/**
 * Stateless rendering of the Stats tab, laid out as Lattice's Insights: a title, the period, three
 * tiles, then one card per question. A list that grows with the wardrobe shows its first few rows
 * here and the rest on its own page; the page never scrolls through all of it.
 *
 * What was worn (most worn, cost per wear, worn by category) needs a wear in the period; what is owned
 * (never worn, laundry, categories, colors, occasions) is always there.
 */
@Composable
internal fun StatsContent(
    uiState: StatsUiState,
    resolveImagePath: (String?) -> String?,
    onSelectPeriod: (StatPeriod) -> Unit,
    onItemClick: (Long) -> Unit,
    onShowCostPerWear: () -> Unit,
    onShowNeverWorn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    OnTabTappedAgain { scroll.animateScrollTo(0) }
    Column(
        modifier.fillMaxSize().verticalScroll(scroll).padding(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.screen),
    ) {
        Text(
            stringResource(Res.string.stats_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        // Nothing until the first read, so a full wardrobe never opens on "your wardrobe is empty".
        if (!uiState.loaded) return@Column
        if (uiState.overview.totalItems == 0) {
            EmptyState(stringResource(Res.string.stats_empty_no_items))
            return@Column
        }

        PeriodChoice(uiState.selectedPeriod, onSelectPeriod)
        OverviewTiles(uiState.overview)

        // A single piece counts as a wear too; an outfit still counts when its clothes are gone.
        val worn = uiState.overview.wornItems > 0 || uiState.totalLogsCount > 0
        if (!worn) {
            NoLogsCard()
        } else {
            MostWornCard(uiState.mostWorn, resolveImagePath, onItemClick)
            CostPerWearCard(uiState.costPerWear, resolveImagePath, onItemClick, onShowCostPerWear)
        }
        NeverWornCard(uiState.neverWorn.size, onShowNeverWorn)
        if (worn) WornByCategoryCard(uiState.categoryWear, uiState.totalLogsCount)

        LaundryCard(uiState.washStatus)
        OwnedCard(uiState.categorySubcategoryBreakdown)
        ColorsCard(uiState.colorBreakdown)
        OccasionsCard(uiState.occasionBreakdown)
    }
}
