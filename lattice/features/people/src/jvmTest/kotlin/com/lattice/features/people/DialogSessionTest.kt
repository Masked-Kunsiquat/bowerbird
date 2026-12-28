package com.lattice.features.people

import androidx.compose.runtime.mutableIntStateOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DialogSessionTest {
    private val saves = DialogSaves()
    private val token = mutableIntStateOf(0)
    private val dialogs = DialogSession(saves, token, clearMessage = {}, hide = {})
    private val answers = mutableListOf<(Boolean) -> Unit>()

    /** Both taps land before the dialog redraws with Save off, so only this check stops the second. */
    @Test fun aDoubleTapSavesOnce() {
        dialogs.open {}
        repeat(2) { dialogs.save { answers += it } }
        assertEquals(1, answers.size)
        answers.single()(false)
        dialogs.save { answers += it }
        assertEquals(2, answers.size)
    }

    /** One dialog opened straight from another: the first one's save is not the second's. */
    @Test fun aSaveBelongsToTheDialogItStartedIn() {
        dialogs.open {}
        dialogs.save { answers += it }
        dialogs.open {}
        answers.single()(true)
        assertFalse(token.intValue in saves.done.value)
        dialogs.save { answers += it }
        assertEquals(2, answers.size)
    }
}
