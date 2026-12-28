package com.closet.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

/**
 * What a text field shows while its text is also being stored. A field that shows the stored value
 * itself gets each letter back late, and by then its cursor has moved: letters end up in the wrong
 * place (#345). So what was typed wins until it is stored and the field has lost focus.
 */
@Stable
internal class FieldText(stored: String) {
    private var stored by mutableStateOf(stored)
    private var typed by mutableStateOf<String?>(null)
    private var focused = false

    val text: String get() = typed ?: stored
    val modifier = Modifier.onFocusChanged { onFocus(it.hasFocus) }

    fun onType(text: String) {
        typed = text
    }

    fun onStored(value: String) {
        stored = value
        settle()
    }

    fun onFocus(hasFocus: Boolean) {
        focused = hasFocus
        settle()
    }

    private fun settle() {
        if (!focused && typed == stored) typed = null
    }
}

@Composable
internal fun rememberFieldText(stored: String): FieldText =
    remember { FieldText(stored) }.apply { onStored(stored) }
