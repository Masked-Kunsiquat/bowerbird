package shared.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import shared.ui.testing.TestTheme

/** The error line over a pinned Save of a form (#165). */
@OptIn(ExperimentalTestApi::class)
class PinnedSaveBarTest {
    @Test fun errorShowsAboveSaveAndDisabledSaveDoesNothing() = runComposeUiTest {
        var saved = 0
        var enabled by mutableStateOf(false)
        setContent {
            TestTheme {
                PinnedSaveBar(saveText = "Save", enabled = enabled, onSave = { saved++ }, error = "Couldn't save")
            }
        }
        onNodeWithText("Couldn't save").assertExists()
        assertTrue(
            onNodeWithText("Couldn't save").getBoundsInRoot().top < onNodeWithText("Save").getBoundsInRoot().top,
        )
        onNodeWithText("Save").assertIsNotEnabled()
        onNodeWithText("Save").performClick()
        assertEquals(0, saved)

        enabled = true
        waitForIdle()
        onNodeWithText("Save").assertIsEnabled()
        onNodeWithText("Save").performClick()
        assertEquals(1, saved)
    }

    @Test fun saveStepsAsideOnlyForAKeyboardThatLeavesNoRoom() {
        assertTrue(saveHasRoom(window = 640.dp, keyboard = 300.dp))
        assertFalse(saveHasRoom(window = 360.dp, keyboard = 200.dp))
        // No keyboard to close, so Save has to stay.
        assertTrue(saveHasRoom(window = 200.dp, keyboard = 0.dp))
    }
}
