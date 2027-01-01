package com.lattice.core.ui.text

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import shared.ui.text.UiText

/** A day and time ("Dec 4, 9:20 PM"), as [formatShortDate] and the phone's clock show them. */
data class DateTimeText(val at: LocalDateTime, val today: LocalDate) : UiText.Custom {
    @Composable
    override fun shown(): String = format(LocalUses24HourClock.current)

    // No clock setting here: a message with a time in it is shown by a screen, through text().
    override suspend fun resolved(): String = format(uses24Hour = false)

    private fun format(uses24Hour: Boolean): String = "${formatShortDate(at.date, today)}, ${formatTime(at.time, uses24Hour)}"
}
