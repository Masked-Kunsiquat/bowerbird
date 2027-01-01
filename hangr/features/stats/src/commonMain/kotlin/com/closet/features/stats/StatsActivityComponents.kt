package com.closet.features.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.closet.core.data.dao.BreakdownRow
import com.closet.core.data.dao.CostPerWearItem
import com.closet.core.data.dao.StatItem
import com.closet.core.data.dao.StatsOverview
import com.closet.core.ui.components.ItemRow
import com.closet.features.stats.resources.Res
import com.closet.features.stats.resources.stats_cd_total_items
import com.closet.features.stats.resources.stats_cd_total_value
import com.closet.features.stats.resources.stats_cd_total_value_unknown
import com.closet.features.stats.resources.stats_cd_worn_pct
import com.closet.features.stats.resources.stats_headline_items
import com.closet.features.stats.resources.stats_headline_value
import com.closet.features.stats.resources.stats_headline_worn
import com.closet.features.stats.resources.stats_never_worn_empty
import com.closet.features.stats.resources.stats_never_worn_items
import com.closet.features.stats.resources.stats_no_logs_subtitle
import com.closet.features.stats.resources.stats_no_logs_title
import com.closet.features.stats.resources.stats_period_30_days
import com.closet.features.stats.resources.stats_period_90_days
import com.closet.features.stats.resources.stats_period_all_time
import com.closet.features.stats.resources.stats_period_this_year
import com.closet.features.stats.resources.stats_section_cost_per_wear
import com.closet.features.stats.resources.stats_section_most_worn
import com.closet.features.stats.resources.stats_section_never_worn
import com.closet.features.stats.resources.stats_section_wear_by_category
import com.closet.features.stats.resources.stats_show_all
import com.closet.features.stats.resources.stats_total_logs
import com.closet.features.stats.resources.stats_wear_badge
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.ChoiceRow
import shared.ui.components.SectionCard
import shared.ui.components.SettingRow
import shared.ui.components.StatTile
import shared.ui.theme.Spacing

/** How many rows of a list that grows with the wardrobe Stats shows itself. */
internal const val FIRST_ITEMS = 3

// ─── Period and headline numbers ──────────────────────────────────────────────

/** Shortest first, as in Lattice's Insights. */
private val periodOrder = listOf(StatPeriod.LAST_30, StatPeriod.LAST_90, StatPeriod.THIS_YEAR, StatPeriod.ALL_TIME)

@Composable
internal fun PeriodChoice(selected: StatPeriod, onSelect: (StatPeriod) -> Unit, modifier: Modifier = Modifier) {
    ChoiceRow(periodOrder, selected, { it.label }, onSelect, modifier, tick = false)
}

/** Localized display string for the period. */
internal val StatPeriod.label: String
    @Composable get() = when (this) {
        StatPeriod.ALL_TIME -> stringResource(Res.string.stats_period_all_time)
        StatPeriod.LAST_30 -> stringResource(Res.string.stats_period_30_days)
        StatPeriod.LAST_90 -> stringResource(Res.string.stats_period_90_days)
        StatPeriod.THIS_YEAR -> stringResource(Res.string.stats_period_this_year)
    }

/** Items owned, the share of them worn, and what they cost (without cents from 100 up, to fit its tile). */
@Composable
internal fun OverviewTiles(overview: StatsOverview, modifier: Modifier = Modifier) {
    val worn = if (overview.totalItems > 0) (overview.wornItems * 100.0 / overview.totalItems).roundToInt() else 0
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
        StatTile(
            overview.totalItems.toString(),
            stringResource(Res.string.stats_headline_items),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            description = stringResource(Res.string.stats_cd_total_items, overview.totalItems),
        )
        StatTile(
            "$worn%",
            stringResource(Res.string.stats_headline_worn),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            description = stringResource(Res.string.stats_cd_worn_pct, overview.wornItems, overview.totalItems),
        )
        StatTile(
            overview.totalValue?.let { formatCurrency(it, fractionDigits = if (it < 100) 2 else 0) } ?: "—",
            stringResource(Res.string.stats_headline_value),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            description = overview.totalValue?.let { stringResource(Res.string.stats_cd_total_value, formatCurrency(it)) }
                ?: stringResource(Res.string.stats_cd_total_value_unknown),
        )
    }
}

/** Stands for the wear cards while nothing was worn in the period. */
@Composable
internal fun NoLogsCard(modifier: Modifier = Modifier) {
    SectionCard(stringResource(Res.string.stats_no_logs_title), modifier) {
        Text(
            stringResource(Res.string.stats_no_logs_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ─── Most worn ────────────────────────────────────────────────────────────────

/** The most worn items as a row of photos, each with its number of wears. */
@Composable
internal fun MostWornCard(items: List<StatItem>, resolveImagePath: (String?) -> String?, onItemClick: (Long) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    SectionCard(stringResource(Res.string.stats_section_most_worn), modifier) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.item), modifier = Modifier.fillMaxWidth()) {
            items(items, key = { it.id }) { MostWornPhoto(it, resolveImagePath, onItemClick) }
        }
    }
}

@Composable
private fun MostWornPhoto(item: StatItem, resolveImagePath: (String?) -> String?, onItemClick: (Long) -> Unit) {
    Box(
        Modifier
            .size(88.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onItemClick(item.id) },
    ) {
        AsyncImage(
            model = resolveImagePath(item.imagePath),
            contentDescription = item.name,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.tight),
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text(
                pluralStringResource(Res.plurals.stats_wear_badge, item.wearCount, item.wearCount),
                modifier = Modifier.padding(horizontal = Spacing.tight, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize),
            )
        }
    }
}

// ─── Cost per wear, never worn ────────────────────────────────────────────────

/** The cheapest few per wear; every priced item is on its own page, behind [onShowAll]. */
@Composable
internal fun CostPerWearCard(
    items: List<CostPerWearItem>,
    resolveImagePath: (String?) -> String?,
    onItemClick: (Long) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    SectionCard(stringResource(Res.string.stats_section_cost_per_wear), modifier) {
        Column {
            items.take(FIRST_ITEMS).forEach { item ->
                ItemRow(item.name, resolveImagePath(item.imagePath), onClick = { onItemClick(item.id) }, end = formatCurrency(item.costPerWear))
            }
        }
        if (items.size > FIRST_ITEMS) CardButton(stringResource(Res.string.stats_show_all, items.size), onShowAll)
    }
}

/** How many items were never worn, opening the list of them; or that there are none. */
@Composable
internal fun NeverWornCard(count: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    SectionCard(null, modifier) {
        SettingRow(
            stringResource(Res.string.stats_section_never_worn),
            summary = if (count == 0) {
                stringResource(Res.string.stats_never_worn_empty)
            } else {
                pluralStringResource(Res.plurals.stats_never_worn_items, count, count)
            },
            onClick = onOpen.takeIf { count > 0 },
        )
    }
}

// ─── Worn by category ─────────────────────────────────────────────────────────

/** How often each category was worn, and over how many logged outfits. The bars count only clothes still owned. */
@Composable
internal fun WornByCategoryCard(rows: List<BreakdownRow>, logs: Int, modifier: Modifier = Modifier) {
    SectionCard(stringResource(Res.string.stats_section_wear_by_category), modifier) {
        if (logs > 0) {
            Text(
                pluralStringResource(Res.plurals.stats_total_logs, logs, logs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CountBars(rows)
    }
}

/** [rows] as bars against the largest of all of them, the first few at first. */
@Composable
internal fun CountBars(rows: List<BreakdownRow>) {
    val most = rows.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: return
    FirstRows(rows, FIRST_BARS) { shown ->
        shown.forEach { CountBar(it.label, it.count, it.count.toFloat() / most) }
    }
}

internal const val FIRST_BARS = 5
