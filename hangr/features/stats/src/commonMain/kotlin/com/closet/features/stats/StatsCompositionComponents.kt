package com.closet.features.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.closet.core.data.dao.BreakdownRow
import com.closet.core.data.dao.CategorySubcategoryRow
import com.closet.core.data.dao.ColorBreakdownRow
import com.closet.core.data.model.WashStatus
import com.closet.core.ui.format.parseHexColor
import com.closet.features.stats.resources.Res
import com.closet.features.stats.resources.stats_cd_wash_clean
import com.closet.features.stats.resources.stats_cd_wash_dirty
import com.closet.features.stats.resources.stats_section_category_count
import com.closet.features.stats.resources.stats_section_color
import com.closet.features.stats.resources.stats_section_occasion
import com.closet.features.stats.resources.stats_section_wash_status
import com.closet.features.stats.resources.stats_types_hidden
import com.closet.features.stats.resources.stats_types_shown
import com.closet.features.stats.resources.stats_wash_clean
import com.closet.features.stats.resources.stats_wash_dirty
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.SectionCard
import shared.ui.components.StatTile
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

// ─── Laundry ──────────────────────────────────────────────────────────────────

/** Clean and dirty items, side by side. */
@Composable
internal fun LaundryCard(rows: List<BreakdownRow>, modifier: Modifier = Modifier) {
    val clean = rows.firstOrNull { it.label == WashStatus.Clean.label }?.count ?: 0
    val dirty = rows.firstOrNull { it.label == WashStatus.Dirty.label }?.count ?: 0
    SectionCard(stringResource(Res.string.stats_section_wash_status), modifier) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
            StatTile(
                clean.toString(),
                stringResource(Res.string.stats_wash_clean),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                description = stringResource(Res.string.stats_cd_wash_clean, clean),
            )
            StatTile(
                dirty.toString(),
                stringResource(Res.string.stats_wash_dirty),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                description = stringResource(Res.string.stats_cd_wash_dirty, dirty),
            )
        }
    }
}

// ─── What you own ─────────────────────────────────────────────────────────────

/** One category of the wardrobe: how many items, and the [types] they are. */
internal data class OwnedCategory(val label: String, val count: Int, val types: List<CategorySubcategoryRow>)

/** The categories, largest first, each with its types as they come (largest first too). */
internal fun List<CategorySubcategoryRow>.toOwnedCategories(): List<OwnedCategory> =
    groupBy { it.categoryLabel }
        .map { (label, types) -> OwnedCategory(label, types.sumOf { it.count }, types) }
        .sortedByDescending { it.count }

/** A bar per category. A tap shows its types, such as shirts and sweaters. */
@Composable
internal fun OwnedCard(rows: List<CategorySubcategoryRow>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    val categories = remember(rows) { rows.toOwnedCategories() }
    val most = categories.first().count.coerceAtLeast(1)
    SectionCard(stringResource(Res.string.stats_section_category_count), modifier) {
        FirstRows(categories, FIRST_BARS) { shown ->
            shown.forEach { key(it.label) { CategoryRow(it, it.count.toFloat() / most) } }
        }
    }
}

@Composable
private fun CategoryRow(category: OwnedCategory, fraction: Float) {
    // A category without types lists only itself: nothing to open.
    val types = category.types.takeUnless { it.size == 1 && it.single().subcategoryLabel == category.label }
    if (types == null) {
        CountBar(category.label, category.count, fraction, end = { Spacer(Modifier.size(24.dp)) })
        return
    }
    var open by rememberSaveable(category.label) { mutableStateOf(false) }
    val state = stringResource(if (open) Res.string.stats_types_shown else Res.string.stats_types_hidden)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        CountBar(
            category.label,
            category.count,
            fraction,
            Modifier.clickable(role = Role.Button) { open = !open }.semantics { stateDescription = state }.padding(vertical = Spacing.tight),
            end = {
                Icon(
                    if (open) AppIcons.ExpandMore else AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            },
        )
        if (open) {
            types.forEach { type ->
                Row(
                    Modifier.fillMaxWidth().padding(start = Spacing.screen, end = 24.dp + Spacing.item).semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(Spacing.item),
                ) {
                    Text(
                        type.subcategoryLabel,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(type.count.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ─── Occasions ────────────────────────────────────────────────────────────────

/** Item count per occasion. */
@Composable
internal fun OccasionsCard(rows: List<BreakdownRow>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    SectionCard(stringResource(Res.string.stats_section_occasion), modifier) { CountBars(rows) }
}

// ─── Colors ───────────────────────────────────────────────────────────────────

/** The clothes' real colors as one bar, and a legend with the count of each. */
@Composable
internal fun ColorsCard(rows: List<ColorBreakdownRow>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    val otherColor = MaterialTheme.colorScheme.outlineVariant
    val (visible, hidden) = remember(rows, otherColor) {
        rows.map { BarSegment(label = it.label, count = it.count, color = parseHexColor(it.hex) ?: otherColor) }
            .withOtherGroup(otherColor = otherColor)
    }
    SectionCard(stringResource(Res.string.stats_section_color), modifier) {
        SegmentedBar(
            segments = visible,
            hiddenSegments = hidden,
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)),
        )
        FirstRows(rows, FIRST_COLORS) { shown ->
            shown.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.screen)) {
                    pair.forEach { ColorLegendRow(it, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private const val FIRST_COLORS = 6

/** Swatch, name and count. The outline keeps black visible on a dark card and white on a light one. */
@Composable
private fun ColorLegendRow(row: ColorBreakdownRow, modifier: Modifier = Modifier) {
    val fallback = MaterialTheme.colorScheme.outlineVariant
    val swatch = remember(row.hex, fallback) { parseHexColor(row.hex) ?: fallback }
    Row(
        modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(swatch).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(row.count.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
