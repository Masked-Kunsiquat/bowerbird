package com.lattice.features.journal.text

import com.lattice.core.ui.testing.english
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import shared.nano.OnDeviceAiException

class AiTextTest {
    @Test fun everyReasonHasText() {
        for (reason in OnDeviceAiException.Reason.entries) {
            assertTrue(reason.text().english().orEmpty().isNotBlank(), reason.name)
        }
        assertEquals(
            "Suggestions only work while Lattice is open on screen.",
            OnDeviceAiException.Reason.BACKGROUND_BLOCKED.text().english(),
        )
    }
}
