package com.lattice.core.ui.text

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import shared.ui.text.text

@OptIn(ExperimentalTestApi::class)
class DateTimeTextTest {
    private val message = DateTimeText(LocalDateTime(2026, 12, 4, 21, 20), today = LocalDate(2026, 12, 20))

    @Test fun aScreenShowsTheTimeOnThePhonesClock() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalUses24HourClock provides true) { Text(message.text()) }
            CompositionLocalProvider(LocalUses24HourClock provides false) { Text(message.text()) }
        }
        onNodeWithText("Dec 4, 21:20").assertExists()
        onNodeWithText("Dec 4, 9:20 PM").assertExists()
    }
}
