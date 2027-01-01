package shared.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TabTapsTest {
    /** A finger on the page stops the scroll with a [CancellationException]; later taps must still work. */
    @Test fun everyTapResetsAlsoAfterOneWasInterrupted() = runComposeUiTest {
        val taps = TabTaps()
        var resets = 0
        setContent {
            CompositionLocalProvider(LocalTabTaps provides taps) {
                OnTabTappedAgain {
                    resets++
                    if (resets == 1) throw CancellationException("the user scrolled")
                }
            }
        }
        for (tap in 1..3) {
            waitForIdle()
            taps.tappedAgain(pageId = null)
            waitForIdle()
            assertEquals(tap, resets)
        }
    }

    @Test fun aTapForAnotherPageResetsNothing() = runComposeUiTest {
        val taps = TabTaps()
        var resets = 0
        setContent { CompositionLocalProvider(LocalTabTaps provides taps) { OnTabTappedAgain { resets++ } } }
        waitForIdle()
        taps.tappedAgain(pageId = "the tab just opened")
        waitForIdle()
        assertEquals(0, resets)
    }
}
