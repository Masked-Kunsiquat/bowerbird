package shared.ui.components

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import shared.ui.testing.TestTheme

@OptIn(ExperimentalTestApi::class)
class ShowMessageTest {
    private var message by mutableStateOf<String?>(null)
    private var inDialog by mutableStateOf(false)
    private var shown = 0
    private var action by mutableStateOf<String?>(null)
    private var key by mutableStateOf<Any?>(null)
    private var acted = 0

    private fun ComposeUiTest.show() {
        mainClock.autoAdvance = false
        setContent {
            TestTheme {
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
                    action,
                    onAction = { acted++ },
                    key = key,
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

    @Test fun aTapOnTheActionIsNotReportedAsShown() = runComposeUiTest {
        action = "" // not read yet
        message = "Marked"
        show()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Marked").assertDoesNotExist()
        action = "Undo"
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Undo").performClick()
        mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(1, 0), listOf(acted, shown))
    }

    /** The second one gets its whole time, not what the first had left. */
    @Test fun twoMessagesInTheSameWordsAreTwo() = runComposeUiTest {
        action = "Undo"
        message = "With Sam"
        key = 1
        show()
        mainClock.advanceTimeBy(9_000)
        key = 2
        mainClock.advanceTimeBy(8_000)
        onNodeWithText("With Sam").assertExists()
        assertEquals(0, shown)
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
