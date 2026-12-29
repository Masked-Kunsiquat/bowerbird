package com.lattice.features.journal.entry

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.tokens.FoundName
import com.lattice.core.data.tokens.unlinkedNames
import com.lattice.core.ui.icons.LatticeIcons
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.link_name
import com.lattice.features.journal.resources.link_name_dismiss
import com.lattice.features.journal.resources.link_name_which
import org.jetbrains.compose.resources.stringResource

/**
 * "Link Mira Calder?" under or over a text box (#38): the first name in [field] that is written out and not linked, one
 * name at a time. A tap turns it into the `@handle`, which is a mention and never contact. Turned down, a person is not
 * offered again until [textId] changes. [fits] says whether the box can hold a text: a link that doesn't fit is not made.
 */
@Composable
internal fun NameLinks(field: TextFieldState, people: List<PersonSummary>, textId: Int, fits: (CharSequence) -> Boolean) {
    var turnedDown by rememberSaveable(textId) { mutableStateOf(emptyList<Long>()) }
    val text = field.text.toString()
    val found = remember(text, people, turnedDown) { firstOffer(text, people, turnedDown) } ?: return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            for (person in found.people) {
                TextButton(onClick = {
                    // Looked up again: a keystroke may have come in since the last composition.
                    val now = firstOffer(field.text.toString(), people, turnedDown)?.takeIf { person in it.people }
                    if (now != null) field.link(now, person, fits)
                }) {
                    val name = person.displayName
                    Text(
                        if (found.people.size ==
                            1
                        ) {
                            stringResource(Res.string.link_name, name)
                        } else {
                            stringResource(Res.string.link_name_which, name, person.handle)
                        },
                    )
                }
            }
        }
        IconButton(onClick = { turnedDown = turnedDown + found.people.map { it.id } }) {
            Icon(LatticeIcons.Close, contentDescription = stringResource(Res.string.link_name_dismiss, found.people.first().displayName))
        }
    }
}

private fun firstOffer(text: String, people: List<PersonSummary>, turnedDown: List<Long>): FoundName? =
    unlinkedNames(text, people).firstOrNull { name -> name.people.none { it.id in turnedDown } }

/** Puts [person]'s handle over [name], and leaves the cursor where the writer had it. */
private fun TextFieldState.link(name: FoundName, person: PersonSummary, fits: (CharSequence) -> Boolean) {
    // At the end a space, so the next word doesn't become part of the handle.
    val handle = if (name.end == text.length) "@${person.handle} " else "@${person.handle}"
    // edit {} skips the input transformation, so the budget is checked here.
    if (!fits(text.toString().replaceRange(name.start, name.end, handle))) return
    val cursor = selection.end
    edit {
        replace(name.start, name.end, handle)
        selection = TextRange(
            when {
                cursor <= name.start -> cursor
                cursor < name.end -> name.start + handle.length
                else -> cursor + handle.length - (name.end - name.start)
            },
        )
    }
}
