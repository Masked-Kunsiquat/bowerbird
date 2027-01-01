package com.lattice.core.ui.text

import com.lattice.core.data.util.AppError
import com.lattice.core.data.util.InputProblem
import com.lattice.core.ui.testing.english
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import shared.ui.text.UiText

class RefusalTextTest {
    @Test fun everyProblemHasText() {
        for (p in InputProblem.entries) {
            val sentence = p.text().english()!!
            assertTrue(sentence.isNotBlank(), p.name)
            assertNotEquals(p.name, sentence)
        }
    }

    @Test fun aWrappedRefusalIsFound() {
        val wrapped = AppError.DatabaseError.QueryError(AppError.ValidationError.Refused(InputProblem.LINK_TO_SELF))
        assertEquals("A person cannot be linked to themselves.", wrapped.refusalText(UiText.Raw("fallback")).english())
    }

    @Test fun anythingElseIsTheFallback() {
        assertEquals("fallback", IllegalStateException("disk").refusalText(UiText.Raw("fallback")).english())
    }
}
