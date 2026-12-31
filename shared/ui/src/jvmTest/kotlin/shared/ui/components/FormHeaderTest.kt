package shared.ui.components

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import shared.ui.testing.TestTheme

/** The Close-and-trailing row of a form (#165). */
@OptIn(ExperimentalTestApi::class)
class FormHeaderTest {
    @Test fun closeCallsOnCloseAndTrailingShows() = runComposeUiTest {
        var closed = 0
        setContent {
            TestTheme {
                FormHeader(closeText = "Close", onClose = { closed++ }) { Text("22:10") }
            }
        }
        onNodeWithText("22:10").assertExists()
        onNodeWithText("Close").performClick()
        assertEquals(1, closed)
    }
}
