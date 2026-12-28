package com.closet.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
 * place (#345). So the typed [text] wins while the field has focus, and the stored one otherwise.
 */
@Stable
internal class FieldText(stored: String) {
    var text by mutableStateOf(stored)
    var focused by mutableStateOf(false)
        private set
    val modifier = Modifier.onFocusChanged { focused = it.hasFocus }
}

@Composable
internal fun rememberFieldText(stored: String): FieldText {
    val field = remember { FieldText(stored) }
    LaunchedEffect(stored, field.focused) { if (!field.focused) field.text = stored }
    return field
}
