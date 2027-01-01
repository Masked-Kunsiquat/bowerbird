package com.closet.features.recommendations.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.ui.components.OutfitReasons
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_checkroom
import com.closet.features.recommendations.RecommendationUiState
import com.closet.features.recommendations.engine.EngineItem
import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.engine.key
import com.closet.features.recommendations.model.WeatherConditions
import com.closet.features.recommendations.resources.Res
import com.closet.features.recommendations.resources.recs_action_others
import com.closet.features.recommendations.resources.recs_action_save
import com.closet.features.recommendations.resources.recs_action_saved
import com.closet.features.recommendations.resources.recs_action_wear_today
import com.closet.features.recommendations.resources.recs_action_worn_today
import com.closet.features.recommendations.resources.recs_ask_change
import com.closet.features.recommendations.resources.recs_asked_any
import com.closet.features.recommendations.resources.recs_asked_from
import com.closet.features.recommendations.resources.recs_asked_rain
import com.closet.features.recommendations.resources.recs_asked_range
import com.closet.features.recommendations.resources.recs_asked_up_to
import com.closet.features.recommendations.resources.recs_asked_wash
import com.closet.features.recommendations.resources.recs_asked_wind
import com.closet.features.recommendations.resources.recs_in_the_wash
import com.closet.features.recommendations.resources.recs_page_last
import com.closet.features.recommendations.resources.recs_page_next
import com.closet.features.recommendations.resources.recs_title
import com.closet.features.recommendations.shownTemp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing
import shared.ui.theme.isLargeText

/** The suggested outfits, one at a time, with what was asked above them and what to do below. */
@Composable
internal fun SuggestionsPage(
    results: RecommendationUiState.Results,
    occasionName: String?,
    unit: TemperatureUnit,
    resolveImage: (String?) -> String?,
    worn: Set<Set<Long>>,
    saved: Set<Set<Long>>,
    onChange: () -> Unit,
    onWearToday: (OutfitCombo) -> Unit,
    onSave: (OutfitCombo) -> Unit,
    onShowOthers: () -> Unit,
    onBack: () -> Unit,
    snackbar: SnackbarHostState,
) {
    val combos = results.combos
    val pager = rememberPagerState { combos.size }
    val combo = combos[pager.currentPage.coerceIn(combos.indices)]
    val actions: @Composable () -> Unit = {
        Actions(
            isWorn = combo.key() in worn,
            isSaved = combo.key() in saved,
            onWearToday = { onWearToday(combo) },
            onSave = { onSave(combo) },
            onShowOthers = onShowOthers,
        )
    }
    val largeText = isLargeText()
    // On a phone held sideways, or with very large text, pinned buttons would leave no room for the clothes.
    val pinned = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= 480.dp && !largeText

    SubPageScaffold(
        title = stringResource(Res.string.recs_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (pinned) {
                Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) { actions() }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.item),
                horizontalArrangement = Arrangement.spacedBy(Spacing.item),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    asked(occasionName, results.weather, results.includeWash, unit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onChange) { Text(stringResource(Res.string.recs_ask_change)) }
            }
            RelaxationNotes(results.notes, Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.tight))
            if (combos.size > 1) PageLine(pager, combos.size)
            // All pages stay composed, so that the height doesn't change while swiping.
            HorizontalPager(pager, beyondViewportPageCount = combos.size, verticalAlignment = Alignment.Top) { page ->
                Column(Modifier.padding(Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.screen)) {
                    OutfitReasons(combos[page].reasons)
                    Pieces(combos[page].items, resolveImage)
                }
            }
            if (!pinned) actions()
        }
    }
}

@Composable
private fun Actions(isWorn: Boolean, isSaved: Boolean, onWearToday: () -> Unit, onSave: () -> Unit, onShowOthers: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.item),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        Button(onClick = onWearToday, enabled = !isWorn, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(if (isWorn) Res.string.recs_action_worn_today else Res.string.recs_action_wear_today))
        }
        val save: @Composable (Modifier) -> Unit = {
            OutlinedButton(onClick = onSave, enabled = !isSaved, modifier = it) {
                Text(stringResource(if (isSaved) Res.string.recs_action_saved else Res.string.recs_action_save), textAlign = TextAlign.Center)
            }
        }
        val others: @Composable (Modifier) -> Unit = {
            OutlinedButton(onClick = onShowOthers, modifier = it) { Text(stringResource(Res.string.recs_action_others), textAlign = TextAlign.Center) }
        }
        if (isLargeText()) {
            save(Modifier.fillMaxWidth())
            others(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                save(Modifier.weight(1f))
                others(Modifier.weight(1f))
            }
        }
    }
}

/** What was asked, in one line: "Work/Business · 40 to 55 °F · rain". */
@Composable
private fun asked(occasion: String?, weather: WeatherConditions?, includeWash: Boolean, unit: TemperatureUnit): String {
    val low = weather?.tempLowC?.let { shownTemp(it, unit) }
    val high = weather?.tempHighC?.let { shownTemp(it, unit) }
    val degrees = unit.label
    return listOfNotNull(
        occasion ?: stringResource(Res.string.recs_asked_any),
        when {
            low != null && high != null -> stringResource(Res.string.recs_asked_range, low, high, degrees)
            low != null -> stringResource(Res.string.recs_asked_from, low, degrees)
            high != null -> stringResource(Res.string.recs_asked_up_to, high, degrees)
            else -> null
        },
        if (weather?.isRaining == true) stringResource(Res.string.recs_asked_rain) else null,
        if (weather?.isWindy == true) stringResource(Res.string.recs_asked_wind) else null,
        if (includeWash) stringResource(Res.string.recs_asked_wash) else null,
    ).joinToString(" · ")
}

/** The dots and "1 of 3, swipe for the next". The dots say nothing the words don't. */
@Composable
private fun PageLine(pager: PagerState, count: Int) {
    val page = pager.currentPage
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val color = if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Spacer(Modifier.size(8.dp).clip(CircleShape).background(color))
        }
        Text(
            stringResource(if (page < count - 1) Res.string.recs_page_next else Res.string.recs_page_last, page + 1, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Pieces(items: List<EngineItem>, resolveImage: (String?) -> String?) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / 200.dp).toInt().coerceIn(2, 4)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                    row.forEach { Piece(it, resolveImage(it.imagePath), Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Piece(item: EngineItem, image: String?, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.28f).clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                AsyncImage(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(
                    painterResource(CoreRes.drawable.ic_symbol_checkroom),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp),
                )
            }
        }
        Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!item.isClean) {
            Text(
                stringResource(Res.string.recs_in_the_wash),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}
