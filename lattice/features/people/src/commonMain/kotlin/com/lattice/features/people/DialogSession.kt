package com.lattice.features.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The dialogs of one page and their saves, so that a slow save never closes a dialog opened after its
 * own, and a second tap on Save never saves twice. The page keeps which dialog is open; it opens, closes
 * and saves through here. A failure's message shows in the open dialog, so every step clears the last one.
 */
@Stable
internal class DialogSession(
    private val saves: DialogSaves,
    /** Counts up whenever a dialog opens or closes: a save that finishes late can tell whether its dialog is still the one on screen. */
    private val token: MutableIntState,
    private val clearMessage: () -> Unit,
    private val hide: () -> Unit,
) {
    /** While its save runs, the open dialog waits (#139); only its own failure lets it try again. */
    val saving: Boolean
        @Composable get() {
            val running by saves.saving.collectAsState()
            return token.intValue in running
        }

    /** Opens a dialog: [show] makes it the page's. */
    fun open(show: () -> Unit) {
        clearMessage()
        token.intValue++
        show()
    }

    fun close() {
        token.intValue++
        hide()
        clearMessage()
    }

    /**
     * Starts the open dialog's save, once: a second tap before the dialog redraws does nothing. The
     * dialog closes when [run] answers that it was saved, also if a rotation rebuilt the page
     * meanwhile; not if that dialog is gone or replaced by then.
     */
    fun save(run: (onDone: (saved: Boolean) -> Unit) -> Unit) {
        val started = token.intValue
        if (started in saves.saving.value) return
        // A message still showing belongs to the last try: cleared, so this try's failure shows.
        clearMessage()
        saves.start(started)
        run { saved -> if (saved) saves.finish(started) else saves.failed(started) }
    }
}

/** [saves] belongs to the page's ViewModel; [hide] forgets the open dialog. */
@Composable
internal fun rememberDialogSession(saves: DialogSaves, onMessageShown: () -> Unit, hide: () -> Unit): DialogSession {
    val token = rememberSaveable { mutableIntStateOf(0) }
    val clearMessage by rememberUpdatedState(onMessageShown)
    val hideDialog by rememberUpdatedState(hide)
    val session = remember(saves, token) { DialogSession(saves, token, { clearMessage() }, { hideDialog() }) }
    CloseOnSave(saves, token.intValue, session::close)
    return session
}

/**
 * Carries "the save started from dialog N has finished" from a save to its page. The screen's
 * ViewModel owns it, so it outlives a rotation: the rebuilt page still closes the dialog the save
 * came from, and only while that dialog is still the one open (the page's dialog token is saveable).
 * Every finished token is kept until the page uses it, so saves that finish out of order (or
 * several during one rotation) are not lost; tokens only grow, so older ones never match again.
 */
class DialogSaves {
    private val finished = MutableStateFlow<Set<Int>>(emptySet())
    val done: StateFlow<Set<Int>> = finished.asStateFlow()

    private val running = MutableStateFlow<Set<Int>>(emptySet())

    /** The dialogs whose save is still running: each waits, Save included, until it answers (#139). */
    val saving: StateFlow<Set<Int>> = running.asStateFlow()

    fun start(token: Int) {
        running.update { it + token }
    }

    fun finish(token: Int) {
        running.update { it - token }
        finished.update { it + token }
    }

    /** [token]'s save failed (the page shows why): that dialog, and only it, may try again. */
    fun failed(token: Int) {
        running.update { it - token }
    }

    /** Drops [token] and every older one: they belong to dialogs that are gone. */
    fun consumeUpTo(token: Int) {
        finished.update { set -> set.filterTo(HashSet()) { it > token } }
    }
}

/** Calls [close] when [saves] reports that the save from the dialog with [token] has finished. */
@Composable
private fun CloseOnSave(saves: DialogSaves, token: Int, close: () -> Unit) {
    val done by saves.done.collectAsState()
    LaunchedEffect(done, token) {
        if (token in done) {
            saves.consumeUpTo(token)
            close()
        }
    }
}
