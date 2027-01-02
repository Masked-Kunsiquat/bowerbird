package com.closet.features.outfits

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.dao.CalendarDay
import com.closet.core.data.dao.LogPiece
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.ui.theme.ClosetTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import shared.ui.text.UiText

@OptIn(ExperimentalTestApi::class)
class JournalContentTest {
    private val picked = mutableListOf<String>()
    private val deleted = mutableListOf<Long>()
    private val edited = mutableListOf<Long>()

    private fun log(id: Long, name: String) = OutfitLogWithMeta(
        id, outfitId = null, date = "2026-12-17", isOotd = 1, notes = null, temperatureLow = null, temperatureHigh = null,
        weatherCondition = null, precipitationMm = null, windSpeedKmh = null, createdAt = "", outfitName = name, itemCount = 2,
    )

    private val open = JournalUiState(
        currentYearMonth = YearMonth(2026, 12),
        today = LocalDate(2026, 12, 20),
        calendarDays = listOf(CalendarDay("2026-12-17", logCount = 1, hasOotd = 1)),
        selectedDate = "2026-12-17",
        logs = listOf(JournalLog(log(7, "Winter commute"), listOf(LogPiece(7, "Gray scarf", null), LogPiece(7, "Brown boots", null)))),
    )

    private fun ComposeUiTest.show(state: JournalUiState) = setContent {
        ClosetTheme {
            JournalContent(
                state, outfits = emptyList(), onPreviousMonth = {}, onNextMonth = {}, onDayClick = { picked += it }, onShowToday = {}, onOotdToggle = {},
                onDeleteLog = { deleted += it.id }, onAddLog = {}, onDismissPicker = {}, onOutfitSelected = {}, onEditLog = { edited += it.id },
                onDismissEdit = {}, onSaveEdit = { _, _ -> }, resolveImage = { null }, onForecastChipClick = {}, onDismissForecastSheet = {},
            )
        }
    }

    @Test fun theDayPickedAndEveryPieceWornAreUnderTheCalendar() = runComposeUiTest {
        show(open)
        onNodeWithContentDescription("December 17, outfit of the day logged", substring = true).assertIsSelected()
        for (text in listOf("Thursday, December 17", "Winter commute", "2 pieces", "Gray scarf", "Brown boots")) {
            onNodeWithText(text, useUnmergedTree = true).assertExists()
        }
    }

    @Test fun aSaveThatFailedSaysSoInTheSheet() = runComposeUiTest {
        show(open.copy(editingLog = log(7, "Winter commute"), editError = UiText.Raw("The phone is full")))
        onNodeWithText("The phone is full").assertExists()
    }

    @Test fun aTapOnADayPicksItAndADayToComeCannotBePicked() = runComposeUiTest {
        show(open)
        onNodeWithContentDescription("December 20, today", substring = true).performClick()
        assertEquals(listOf("2026-12-20"), picked)
        onNode(hasContentDescription("December 21", substring = true)).assertIsNotEnabled()
    }

    @Test fun deletingAsksFirst() = runComposeUiTest {
        show(open)
        onNodeWithContentDescription("More options for Winter commute").performScrollTo().performClick()
        onNodeWithText("Delete").performClick()
        assertEquals(emptyList(), deleted)
        onNodeWithTag("confirm-delete").performClick()
        assertEquals(listOf(7L), deleted)
        assertEquals(emptyList(), edited)
    }

    @Test fun anUnreadDayIsNotCalledEmpty() = runComposeUiTest {
        show(open.copy(logs = null))
        onNodeWithText("No outfits logged for this day").assertDoesNotExist()
    }
}
