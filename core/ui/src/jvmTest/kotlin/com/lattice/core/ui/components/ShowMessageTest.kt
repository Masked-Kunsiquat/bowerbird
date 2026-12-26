package com.lattice.core.ui.components

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.lattice.core.ui.theme.LatticeTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ShowMessageTest {
    private var message by mutableStateOf<String?>(null)
    private var inDialog by mutableStateOf(false)
    private var shown = 0

    private fun ComposeUiTest.show() {
        mainClock.autoAdvance = false
        setContent {
            LatticeTheme {
                val snackbar = remember { SnackbarHostState() }
                SnackbarHost(snackbar)
                ShowMessage(
                    snackbar,
                    message,
                    onShown = {
                        shown++
                        message = null
                    },
                    inDialog,
                )
            }
        }
    }

    /** Told "shown" too early, the view model clears the message and the snackbar goes at once. */
    @Test fun itStaysOnScreenAndIsReportedOnlyAfterwards() = runComposeUiTest {
        show()
        message = "Couldn't save"
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Couldn't save").assertExists()
        assertEquals(0, shown)
        mainClock.advanceTimeBy(10_000)
        onNodeWithText("Couldn't save").assertDoesNotExist()
        assertEquals(1, shown)
    }

    @Test fun anOpenDialogShowsItItself() = runComposeUiTest {
        inDialog = true
        message = "Couldn't save"
        show()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Couldn't save").assertDoesNotExist()
        assertEquals(0, shown)
        inDialog = false
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Couldn't save").assertExists()
    }
}
