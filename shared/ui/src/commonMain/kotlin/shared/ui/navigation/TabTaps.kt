package shared.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/** Taps on the tab that is already open. An app makes one and hands it to its screens as [LocalTabTaps]. */
class TabTaps {
    private val _again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val again: SharedFlow<Unit> = _again

    /** The open tab was tapped again. */
    fun tappedAgain() {
        _again.tryEmit(Unit)
    }
}

val LocalTabTaps = staticCompositionLocalOf { TabTaps() }

/**
 * Runs [reset] when the user taps the tab they are on. A tab's first page goes back to how it opens:
 * scrolled to its start, searches and filters cleared. What the user set to stay (an order, a
 * period) and anything typed but not saved are left alone.
 */
@Composable
fun OnTabTappedAgain(reset: suspend () -> Unit) {
    val taps = LocalTabTaps.current
    val latest by rememberUpdatedState(reset)
    // A launch per tap: a scroll that the user's finger stops cancels only itself, not the listening.
    LaunchedEffect(taps) { taps.again.collect { launch { latest() } } }
}
