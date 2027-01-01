package com.closet.features.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.closet.core.data.dao.ItemWearLog
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.data.model.SizeSystemEntity
import com.closet.core.data.model.WashStatus
import com.closet.core.ui.format.formatCurrency
import com.closet.core.ui.format.formatDateLong
import com.closet.core.ui.format.formatMonthYear
import com.closet.core.ui.format.parseHexColor
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_check_circle_filled
import com.closet.core.ui.resources.ic_symbol_image
import com.closet.core.ui.resources.ic_symbol_star_filled
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_colors
import com.closet.features.wardrobe.resources.wardrobe_detail_purchased
import com.closet.features.wardrobe.resources.wardrobe_details
import com.closet.features.wardrobe.resources.wardrobe_field_none
import com.closet.features.wardrobe.resources.wardrobe_field_status
import com.closet.features.wardrobe.resources.wardrobe_log_wear
import com.closet.features.wardrobe.resources.wardrobe_materials
import com.closet.features.wardrobe.resources.wardrobe_notes
import com.closet.features.wardrobe.resources.wardrobe_occasions
import com.closet.features.wardrobe.resources.wardrobe_patterns
import com.closet.features.wardrobe.resources.wardrobe_seasons
import com.closet.features.wardrobe.resources.wardrobe_size
import com.closet.features.wardrobe.resources.wardrobe_stat_cpw
import com.closet.features.wardrobe.resources.wardrobe_stat_cpw_na
import com.closet.features.wardrobe.resources.wardrobe_stat_wash
import com.closet.features.wardrobe.resources.wardrobe_stat_wears
import com.closet.features.wardrobe.resources.wardrobe_wear_history
import com.closet.features.wardrobe.resources.wardrobe_wear_history_all
import com.closet.features.wardrobe.resources.wardrobe_wear_history_empty
import com.closet.features.wardrobe.resources.wardrobe_wear_history_ootd
import com.closet.features.wardrobe.resources.wardrobe_wear_history_untitled
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.EmptyState
import shared.ui.components.SectionCard
import shared.ui.components.SettingRow
import shared.ui.components.StatTile
import shared.ui.icons.AppIcons
import shared.ui.theme.LocalStatusColors
import shared.ui.theme.Spacing

/** How many wears a piece's page shows before "Show all". */
private const val WEARS_SHOWN = 3

/** More dots than this would leave no room for the names of the colors. */
internal const val MAX_DOTS = 4

/** A piece's page under its bar: the photo, its numbers, "Log wear", and cards for what Hangr knows about it. */
@Composable
internal fun ClothingDetailContent(
    detail: ClothingItemDetail,
    sizeSystems: List<SizeSystemEntity>,
    wearHistory: List<ItemWearLog>,
    image: String?,
    isRedetecting: Boolean,
    onToggleWash: () -> Unit,
    onLogWear: () -> Unit,
    onPickStatus: () -> Unit,
    onPick: (AttributePicker) -> Unit,
    onEdit: () -> Unit,
    onOpenDay: (date: String) -> Unit,
    onShowAllWears: () -> Unit,
    modifier: Modifier = Modifier,
    nameCutShort: Boolean = false,
    debugCard: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.screen),
    ) {
        Photo(image)
        NameLines(detail, nameCutShort)
        StatTiles(detail, onToggleWash)
        Button(onClick = onLogWear, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(CoreRes.drawable.ic_symbol_check_circle_filled), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.wardrobe_log_wear))
        }
        DetailsCard(detail, sizeSystems, isRedetecting, onPickStatus, onPick, onEdit)
        val notes = detail.item.notes
        if (!notes.isNullOrBlank()) {
            SectionCard(stringResource(Res.string.wardrobe_notes)) { Text(notes, style = MaterialTheme.typography.bodyLarge) }
        }
        SectionCard(stringResource(Res.string.wardrobe_wear_history)) {
            if (wearHistory.isEmpty()) EmptyState(stringResource(Res.string.wardrobe_wear_history_empty))
            for (log in wearHistory.take(WEARS_SHOWN)) WearRow(log, onClick = { onOpenDay(log.date) })
            if (wearHistory.size > WEARS_SHOWN) {
                TextButton(onClick = onShowAllWears) { Text(stringResource(Res.string.wardrobe_wear_history_all, wearHistory.size)) }
            }
        }
        debugCard()
    }
}

/** The whole photo (the bar has said the name), whatever its shape; the room for it is there before it is read, so nothing below it jumps. */
@Composable
private fun Photo(image: String?) {
    val shape = MaterialTheme.shapes.large
    Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
        if (image != null) {
            // The photo's own shape once it is read, so that its corners are the round ones and a small photo still fills the room.
            var ratio by remember(image) { mutableFloatStateOf(1f) }
            AsyncImage(
                image,
                contentDescription = null,
                modifier = Modifier.aspectRatio(ratio).clip(shape),
                contentScale = ContentScale.Fit,
                onSuccess = { done ->
                    val read = done.result.image
                    if (read.width > 0 && read.height > 0) ratio = read.width.toFloat() / read.height
                },
            )
        } else {
            Box(Modifier.fillMaxSize().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(CoreRes.drawable.ic_symbol_image),
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The brand, and the category with its type; above them the name in full if the bar had no room for it. */
@Composable
private fun NameLines(detail: ClothingItemDetail, nameCutShort: Boolean) {
    val type = listOfNotNull(detail.category?.name, detail.subcategory?.name).joinToString(" · ")
    val brand = detail.brand?.name.orEmpty()
    if (!nameCutShort && brand.isBlank() && type.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        if (nameCutShort) Text(detail.item.name, style = MaterialTheme.typography.headlineSmall)
        if (brand.isNotBlank()) Text(brand, style = MaterialTheme.typography.titleMedium)
        if (type.isNotBlank()) Text(type, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatTiles(detail: ClothingItemDetail, onToggleWash: () -> Unit) {
    val price = detail.item.purchasePrice
    val perWear = if (price != null && detail.wearCount > 0) formatCurrency(price / detail.wearCount) else stringResource(Res.string.wardrobe_stat_cpw_na)
    val dirty = detail.item.washStatus == WashStatus.Dirty
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        StatTile(detail.wearCount.toString(), stringResource(Res.string.wardrobe_stat_wears), modifier = tile)
        StatTile(perWear, stringResource(Res.string.wardrobe_stat_cpw), modifier = tile)
        StatTile(
            detail.item.washStatus.label,
            stringResource(Res.string.wardrobe_stat_wash),
            onClick = onToggleWash,
            modifier = tile,
            // Fixed, not the primary: a red wallpaper would make clean look like dirty.
            valueColor = if (dirty) MaterialTheme.colorScheme.error else LocalStatusColors.current.good,
        )
    }
}

/** One line per detail with what is picked; a tap changes it. */
@Composable
private fun DetailsCard(
    detail: ClothingItemDetail,
    sizeSystems: List<SizeSystemEntity>,
    isRedetecting: Boolean,
    onPickStatus: () -> Unit,
    onPick: (AttributePicker) -> Unit,
    onEdit: () -> Unit,
) {
    SectionCard(stringResource(Res.string.wardrobe_details)) {
        Column {
            DetailRow(stringResource(Res.string.wardrobe_field_status), detail.item.status.label, onPickStatus)
            detail.sizeValue?.let { size ->
                val system = sizeSystems.find { it.id == size.sizeSystemId }?.name?.takeIf { it != "One Size" }
                DetailRow(stringResource(Res.string.wardrobe_size), listOfNotNull(size.value, system).joinToString(" · "), onEdit)
            }
            DetailRow(
                stringResource(Res.string.wardrobe_colors),
                detail.colors.joinToString { it.name },
                onClick = { onPick(AttributePicker.COLORS) },
                dots = detail.colors.mapNotNull { parseHexColor(it.hex) },
                busy = isRedetecting,
            )
            DetailRow(stringResource(Res.string.wardrobe_seasons), detail.seasons.joinToString { it.name }, { onPick(AttributePicker.SEASONS) })
            DetailRow(stringResource(Res.string.wardrobe_occasions), detail.occasions.joinToString { it.name }, { onPick(AttributePicker.OCCASIONS) })
            DetailRow(stringResource(Res.string.wardrobe_materials), detail.materials.joinToString { it.name }, { onPick(AttributePicker.MATERIALS) })
            DetailRow(stringResource(Res.string.wardrobe_patterns), detail.patterns.joinToString { it.name }, { onPick(AttributePicker.PATTERNS) })
            DetailRow(stringResource(Res.string.wardrobe_detail_purchased), purchaseText(detail.item), onEdit)
        }
    }
}

/** When, for how much and where it was bought, as far as known. */
private fun purchaseText(item: ClothingItemEntity): String {
    val month = item.purchaseDate?.let { raw ->
        runCatching { formatMonthYear(LocalDate.parse(raw).let { YearMonth(it.year, it.month) }) }.getOrDefault(raw)
    }
    return listOfNotNull(month, item.purchasePrice?.let { formatCurrency(it) }, item.purchaseLocation?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

/** [label] and its [value] ("None" when blank), after [dots] of color; [busy] shows that it is being worked out. */
@Composable
private fun DetailRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    dots: List<Color> = emptyList(),
    busy: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(label, style = MaterialTheme.typography.bodyMedium, color = muted)
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (dot in dots.take(MAX_DOTS)) ColorDot(dot)
            Text(
                value.ifBlank { stringResource(Res.string.wardrobe_field_none) },
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isBlank()) muted else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
        }
    }
}

/** A swatch, outlined so that a color like the background's can still be seen. */
@Composable
internal fun ColorDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp).clip(CircleShape).background(color).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

/** A day the piece was worn, and in which outfit; a tap opens that day in the journal. */
@Composable
internal fun WearRow(log: ItemWearLog, onClick: () -> Unit) {
    val date = remember(log.date) { runCatching { formatDateLong(LocalDate.parse(log.date)) }.getOrDefault(log.date) }
    SettingRow(
        date,
        summary = log.outfitName?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.wardrobe_wear_history_untitled),
        onClick = onClick,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight), verticalAlignment = Alignment.CenterVertically) {
                if (log.isOotd == 1) {
                    Icon(
                        painterResource(CoreRes.drawable.ic_symbol_star_filled),
                        contentDescription = stringResource(Res.string.wardrobe_wear_history_ootd),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
