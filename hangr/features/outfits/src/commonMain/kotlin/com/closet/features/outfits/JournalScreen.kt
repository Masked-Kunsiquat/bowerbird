package com.closet.features.outfits

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.dao.CalendarDay
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.OutfitWithItems
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherCondition
import com.closet.core.ui.components.UserMessageSnackbarEffect
import com.closet.core.ui.format.formatDayMonthLong
import com.closet.core.ui.format.formatMonthYear
import com.closet.core.ui.format.weekdayNarrow
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_chevron_left
import com.closet.core.ui.resources.ic_symbol_chevron_right
import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.journal_day_logged
import com.closet.features.outfits.resources.journal_day_ootd
import com.closet.features.outfits.resources.journal_day_today
import com.closet.features.outfits.resources.journal_empty_month
import com.closet.features.outfits.resources.journal_next_month
import com.closet.features.outfits.resources.journal_prev_month
import com.closet.features.outfits.resources.journal_title
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.onDay
import kotlinx.datetime.yearMonth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.EmptyState
import shared.ui.navigation.OnTabTappedAgain
import shared.ui.text.text
import shared.ui.theme.Spacing

// ─── Public entry point ───────────────────────────────────────────────────────

/**
 * Journal screen: a month's calendar on top and one day's outfits under it. Tapping a day shows it there.
 *
 * @param pickRequest Not null when the outfit picker should open for today; each new value is a new request.
 */
@Composable
fun JournalScreen(
    initialDate: String? = null,
    pickRequest: String? = null,
    modifier: Modifier = Modifier,
    viewModel: JournalViewModel = koinViewModel(),
) {
    // Once: turning the phone must not take the user back from the day they went to since.
    var handledDate by rememberSaveable { mutableStateOf<String?>(null) }
    var openedDate by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(initialDate) {
        if (initialDate != null && initialDate != handledDate) {
            viewModel.navigateToDate(initialDate)
            openedDate = initialDate
        }
        handledDate = initialDate
    }
    LaunchedEffect(pickRequest) {
        if (pickRequest != null) viewModel.pickOutfitForToday(pickRequest)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val outfits by viewModel.outfits.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    UserMessageSnackbarEffect(viewModel.actionError, snackbarHostState)
    JournalContent(
        uiState = uiState,
        outfits = outfits,
        snackbarHostState = snackbarHostState,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onDayClick = viewModel::selectDate,
        onShowToday = viewModel::showToday,
        onOotdToggle = viewModel::toggleOotd,
        onDeleteLog = viewModel::deleteLog,
        onAddLog = viewModel::openOutfitPicker,
        onDismissPicker = viewModel::dismissOutfitPicker,
        onOutfitSelected = viewModel::logOutfitOnDate,
        onEditLog = viewModel::openLogEdit,
        onDismissEdit = viewModel::dismissLogEdit,
        onSaveEdit = viewModel::saveLogEdit,
        resolveImage = viewModel::resolveImagePath,
        onForecastChipClick = viewModel::openForecastSheet,
        onDismissForecastSheet = viewModel::closeForecastSheet,
        modifier = modifier,
        openedDate = openedDate,
    )
}

// ─── Content (pure / testable) ────────────────────────────────────────────────

@Composable
internal fun JournalContent(
    uiState: JournalUiState,
    outfits: List<OutfitWithItems>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (String) -> Unit,
    onShowToday: () -> Unit,
    onOotdToggle: (OutfitLogWithMeta) -> Unit,
    onDeleteLog: (OutfitLogWithMeta) -> Unit,
    onAddLog: () -> Unit,
    onDismissPicker: () -> Unit,
    onOutfitSelected: (outfitId: Long) -> Unit,
    onEditLog: (OutfitLogWithMeta) -> Unit,
    onDismissEdit: () -> Unit,
    onSaveEdit: (notes: String?, weatherCondition: WeatherCondition?) -> Unit,
    resolveImage: (String?) -> String?,
    onForecastChipClick: () -> Unit,
    onDismissForecastSheet: () -> Unit,
    modifier: Modifier = Modifier,
    /** The day another screen asked for. */
    openedDate: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val today = uiState.today
    val logsByDate = remember(uiState.calendarDays) {
        uiState.calendarDays.associateBy { it.date }
    }
    // With large text the day is below the screen's edge: one tapped or asked for is brought into view.
    val dayInView = remember { BringIntoViewRequester() }
    var tappedDay by remember(openedDate) { mutableStateOf(openedDate) }
    LaunchedEffect(tappedDay, uiState.selectedDate, uiState.logs) {
        if (tappedDay != null && tappedDay == uiState.selectedDate) {
            dayInView.bringIntoView()
            tappedDay = null
        }
    }

    val scroll = rememberScrollState()
    OnTabTappedAgain {
        tappedDay = null
        onShowToday()
        scroll.animateScrollTo(0)
    }

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.screen),
        ) {
            Text(
                stringResource(Res.string.journal_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
                MonthNavHeader(
                    yearMonth = uiState.currentYearMonth,
                    today = today,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                )
                WeekDayRow()
                CalendarGrid(
                    yearMonth = uiState.currentYearMonth,
                    logsByDate = logsByDate,
                    selectedDate = uiState.selectedDate,
                    today = today,
                    onDayClick = {
                        tappedDay = it
                        onDayClick(it)
                    },
                )
            }

            val selectedDate = uiState.selectedDate
            // Nothing until the day has been read, so it never says "no outfits" first.
            if (uiState.logs == null) return@Column
            if (selectedDate == null) {
                EmptyState(stringResource(Res.string.journal_empty_month))
                return@Column
            }
            JournalDaySection(
                date = selectedDate,
                today = today,
                logs = uiState.logs,
                temperatureUnit = uiState.temperatureUnit,
                onAddLog = onAddLog,
                onEditLog = onEditLog,
                onOotdToggle = onOotdToggle,
                onDeleteLog = onDeleteLog,
                resolveImage = resolveImage,
                modifier = Modifier.bringIntoViewRequester(dayInView),
            ) {
                if (uiState.todayForecast != null && selectedDate == today.toString()) {
                    TodayForecastChip(
                        forecast = uiState.todayForecast,
                        temperatureUnit = uiState.temperatureUnit,
                        onClick = onForecastChipClick,
                    )
                }
            }
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }

    if (uiState.showForecastSheet) {
        ForecastSheet(
            forecasts = uiState.upcomingForecast,
            temperatureUnit = uiState.temperatureUnit,
            today = today,
            onDismiss = onDismissForecastSheet,
        )
    }

    val editingLog = uiState.editingLog
    if (editingLog != null) {
        LogEditSheet(log = editingLog, error = uiState.editError?.text(), onDismiss = onDismissEdit, onSave = onSaveEdit)
    } else if (uiState.pickerDate != null) {
        OutfitPickerForDate(
            date = uiState.pickerDate,
            outfits = outfits,
            onDismiss = onDismissPicker,
            onOutfitSelected = onOutfitSelected,
            resolveImage = resolveImage,
        )
    }
}

// ─── Month navigation header ──────────────────────────────────────────────────

@Composable
private fun MonthNavHeader(
    yearMonth: YearMonth,
    today: LocalDate,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val monthLabel = remember(yearMonth) {
        formatMonthYear(yearMonth)
    }
    val isCurrentMonth = yearMonth >= today.yearMonth

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(
                painter = painterResource(CoreRes.drawable.ic_symbol_chevron_left),
                contentDescription = stringResource(Res.string.journal_prev_month),
            )
        }

        Text(
            text = monthLabel,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )

        IconButton(onClick = onNext, enabled = !isCurrentMonth) {
            Icon(
                painter = painterResource(CoreRes.drawable.ic_symbol_chevron_right),
                contentDescription = stringResource(Res.string.journal_next_month),
                tint = if (isCurrentMonth) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

// ─── Week day headers ─────────────────────────────────────────────────────────

@Composable
private fun WeekDayRow(modifier: Modifier = Modifier) {
    val dayNames = remember {
        // Monday-start week (DayOfWeek.entries starts at MONDAY = index 0)
        DayOfWeek.entries.map { weekdayNarrow(it) }
    }
    // Each day says its own weekday.
    Row(modifier = modifier.fillMaxWidth().clearAndSetSemantics {}) {
        dayNames.forEach { name ->
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ─── Calendar grid ────────────────────────────────────────────────────────────

@Composable
private fun CalendarGrid(
    yearMonth: YearMonth,
    logsByDate: Map<String, CalendarDay>,
    selectedDate: String?,
    today: LocalDate,
    onDayClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Monday = 0 offset, Sunday = 6 offset
    val firstDayOffset = yearMonth.onDay(1).dayOfWeek.isoDayNumber - 1
    val daysInMonth = yearMonth.numberOfDays
    val totalCells = firstDayOffset + daysInMonth
    val rows = (totalCells + 6) / 7

    Column(modifier = modifier.fillMaxWidth()) {
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val cellIndex = row * 7 + col
                    val day = cellIndex - firstDayOffset + 1
                    Box(Modifier.weight(1f)) {
                        if (day in 1..daysInMonth) {
                            val dateStr = yearMonth.onDay(day).toString()
                            val calDay = logsByDate[dateStr]
                            DayCell(
                                date = yearMonth.onDay(day),
                                today = today,
                                isSelected = dateStr == selectedDate,
                                hasLog = calDay != null,
                                isOotd = calDay?.hasOotd == 1,
                                onClick = { onDayClick(dateStr) },
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Day cell ─────────────────────────────────────────────────────────────────

/** A day in the calendar; one that hasn't come yet is faint and can't be tapped. */
@Composable
private fun DayCell(
    date: LocalDate,
    today: LocalDate,
    isSelected: Boolean,
    hasLog: Boolean,
    isOotd: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isToday = date == today
    val isFuture = date > today
    val spoken = listOfNotNull(
        formatDayMonthLong(date),
        if (isToday) stringResource(Res.string.journal_day_today) else null,
        when {
            isOotd -> stringResource(Res.string.journal_day_ootd)
            hasLog -> stringResource(Res.string.journal_day_logged)
            else -> null
        },
    ).joinToString(", ")
    val textColor = when {
        isFuture -> colors.onSurface.copy(alpha = 0.38f)
        isSelected -> colors.onPrimaryContainer
        isOotd || isToday -> colors.primary
        else -> colors.onSurface
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(1.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (isSelected) colors.primaryContainer else Color.Transparent)
            .selectable(selected = isSelected, enabled = !isFuture, onClick = onClick)
            .semantics { contentDescription = spoken }
            .heightIn(min = 48.dp)
            .padding(vertical = Spacing.tight),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.tight, Alignment.CenterVertically),
    ) {
        Text(
            text = date.day.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isOotd || isToday) FontWeight.Bold else FontWeight.Normal,
            color = textColor,
            modifier = Modifier.clearAndSetSemantics {},
        )
        // Always there, so that days with and without a log are equally tall.
        Box(
            Modifier.size(4.dp).background(
                when {
                    !hasLog -> Color.Transparent
                    isSelected -> colors.onPrimaryContainer
                    isOotd -> colors.primary
                    else -> colors.onSurfaceVariant
                },
                CircleShape,
            ),
        )
    }
}

// ─── Today's forecast chip ────────────────────────────────────────────────────

@Composable
private fun TodayForecastChip(
    forecast: DailyForecast,
    temperatureUnit: TemperatureUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = "${forecast.condition.label} · " +
                    "${forecast.tempLow.toDisplayTemp(temperatureUnit)} / " +
                    forecast.tempHigh.toDisplayTemp(temperatureUnit),
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(forecast.condition.icon()),
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize),
            )
        },
        modifier = modifier,
    )
}
