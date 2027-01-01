package com.lattice.core.ui.testing

import java.util.Locale
import kotlinx.coroutines.runBlocking
import shared.ui.text.UiText
import shared.ui.text.resolve

private val localeLock = Any()

/**
 * The English text of a view model's message, as the screen would show it; null stays null.
 * Resolved under an English locale whatever the machine's language: plural rules follow the
 * locale even for the English strings (Chinese puts 1 in "other"). The default is restored after.
 */
fun UiText?.english(): String? = this?.let { text ->
    synchronized(localeLock) {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            runBlocking { text.resolve() }
        } finally {
            Locale.setDefault(before)
        }
    }
}
