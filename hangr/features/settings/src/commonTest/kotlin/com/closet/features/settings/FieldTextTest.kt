package com.closet.features.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class FieldTextTest {
    private val field = FieldText("a").apply { onFocus(true) }

    @Test fun lettersStoredLateDoNotChangeWhatIsTyped() {
        field.onType("ab")
        field.onType("abc")
        field.onStored("ab")
        assertEquals("abc", field.text)
    }

    @Test fun leavingAndComingBackBeforeItIsStoredKeepsTheText() {
        field.onType("abc")
        field.onFocus(false)
        assertEquals("abc", field.text)
        field.onFocus(true)
        field.onStored("abc")
        assertEquals("abc", field.text)
    }

    @Test fun onceStoredAndLeftItFollowsTheStoredValue() {
        field.onType("abc")
        field.onStored("abc")
        field.onFocus(false)
        field.onStored("restored")
        assertEquals("restored", field.text)
    }
}
