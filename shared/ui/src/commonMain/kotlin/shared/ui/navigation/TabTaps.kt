package shared.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/** Taps on the tab that is already open. An app makes one and hands it to its screens as [LocalTabTaps]. */
class TabTaps {
    private val _again = MutableSharedFlow<String?>(extraBufferCapacity = 1)
    val again: SharedFlow<String?> = _again

    /** The open tab was tapped again: [page] is its page. */
    fun tappedAgain(page: NavBackStackEntry?) = tappedAgain(page?.id)

    internal fun tappedAgain(pageId: String?) {
        _again.tryEmit(pageId)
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
    // Just after a switch the page being left is still fading out: the tap isn't for that one.
    val page = (LocalLifecycleOwner.current as? NavBackStackEntry)?.id
    // A launch per tap: a scroll that the user's finger stops cancels only itself, not the listening.
    LaunchedEffect(taps, page) { taps.again.collect { if (it == page) launch { latest() } } }
}
