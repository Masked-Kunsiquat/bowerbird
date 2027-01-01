package com.closet.features.outfits

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.closet.core.data.dao.LogPiece
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherCondition
import com.closet.core.ui.format.formatDayMonthLong
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_star
import com.closet.core.ui.resources.ic_symbol_star_filled
import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.journal_day_no_logs
import com.closet.features.outfits.resources.journal_delete_log_confirm_message
import com.closet.features.outfits.resources.journal_delete_log_confirm_title
import com.closet.features.outfits.resources.journal_forecast_today
import com.closet.features.outfits.resources.journal_item_count
import com.closet.features.outfits.resources.journal_log_delete
import com.closet.features.outfits.resources.journal_log_edit
import com.closet.features.outfits.resources.journal_log_more
import com.closet.features.outfits.resources.journal_log_outfit
import com.closet.features.outfits.resources.journal_ootd_set
import com.closet.features.outfits.resources.journal_ootd_unset
import com.closet.features.outfits.resources.outfits_actions_confirm_delete
import com.closet.features.outfits.resources.outfits_gallery_untitled
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.AddButton
import shared.ui.components.ConfirmDialog
import shared.ui.components.EmptyState
import shared.ui.components.SectionCard
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

/** The day under the calendar: its name, "Log outfit", [underHeading] (today's weather) and a card per outfit worn. */
@Composable
internal fun JournalDaySection(
    date: String,
    today: LocalDate,
    logs: List<JournalLog>,
    temperatureUnit: TemperatureUnit,
    onAddLog: () -> Unit,
    onEditLog: (OutfitLogWithMeta) -> Unit,
    onOotdToggle: (OutfitLogWithMeta) -> Unit,
    onDeleteLog: (OutfitLogWithMeta) -> Unit,
    resolveImage: (String?) -> String?,
    modifier: Modifier = Modifier,
    underHeading: @Composable () -> Unit = {},
) {
    var askingToDelete by rememberSaveable(date) { mutableStateOf<Long?>(null) }
    logs.find { it.log.id == askingToDelete }?.let { (log) ->
        ConfirmDialog(
            title = stringResource(Res.string.journal_delete_log_confirm_title),
            text = stringResource(Res.string.journal_delete_log_confirm_message),
            confirmText = stringResource(Res.string.outfits_actions_confirm_delete),
            onConfirm = {
                askingToDelete = null
                onDeleteLog(log)
            },
            onDismiss = { askingToDelete = null },
        )
    }

    val day = parseIsoDateOrNull(date)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (day) {
                    null -> date
                    today -> stringResource(Res.string.journal_forecast_today)
                    else -> formatDayMonthLong(day)
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            AddButton(stringResource(Res.string.journal_log_outfit), onAddLog)
        }
        underHeading()
        if (logs.isEmpty()) EmptyState(stringResource(Res.string.journal_day_no_logs))
        for (entry in logs) {
            LogCard(
                entry = entry,
                temperatureUnit = temperatureUnit,
                resolveImage = resolveImage,
                onEdit = { onEditLog(entry.log) },
                onOotdToggle = { onOotdToggle(entry.log) },
                onDelete = { askingToDelete = entry.log.id },
            )
        }
    }
}

@Composable
private fun LogCard(
    entry: JournalLog,
    temperatureUnit: TemperatureUnit,
    resolveImage: (String?) -> String?,
    onEdit: () -> Unit,
    onOotdToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val log = entry.log
    val name = log.outfitName ?: stringResource(Res.string.outfits_gallery_untitled)
    val facts = listOfNotNull(
        if (log.itemCount > 0) pluralStringResource(Res.plurals.journal_item_count, log.itemCount, log.itemCount) else null,
        WeatherCondition.fromString(log.weatherCondition)?.label,
        listOfNotNull(log.temperatureLow, log.temperatureHigh).joinToString(" / ") { it.toDisplayTemp(temperatureUnit) }.ifEmpty { null },
    ).joinToString(" · ")

    SectionCard(title = null, onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (facts.isNotEmpty()) {
                    Text(facts, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val isOotd = log.isOotd == 1
            IconButton(onClick = onOotdToggle) {
                Icon(
                    painterResource(if (isOotd) CoreRes.drawable.ic_symbol_star_filled else CoreRes.drawable.ic_symbol_star),
                    contentDescription = stringResource(if (isOotd) Res.string.journal_ootd_unset else Res.string.journal_ootd_set, name),
                    tint = if (isOotd) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LogMenu(name, onEdit, onDelete)
        }
        if (entry.pieces.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                for (piece in entry.pieces) Piece(piece, resolveImage(piece.imagePath))
            }
        }
        val notes = log.notes
        if (notes != null) {
            Text(notes, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LogMenu(name: String, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(AppIcons.More, contentDescription = stringResource(Res.string.journal_log_more, name))
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.journal_log_edit)) },
                onClick = {
                    open = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.journal_log_delete)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

/** A piece's photo, or its name when it has none. */
@Composable
private fun Piece(piece: LogPiece, image: String?) {
    Box(
        Modifier.size(72.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            AsyncImage(image, contentDescription = piece.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(
                piece.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Spacing.tight),
            )
        }
    }
}
