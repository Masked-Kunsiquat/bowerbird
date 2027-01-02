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
import com.lattice.core.data.tokens.NameFinder
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.link_name
import com.lattice.features.journal.resources.link_name_dismiss
import com.lattice.features.journal.resources.link_name_which
import org.jetbrains.compose.resources.stringResource
import shared.ui.icons.AppIcons

/**
 * "Link Mira Calder?" by a text box (#38): the first name in [field] that is written out and not linked, one name at a
 * time. A tap turns it into the `@handle`, which is a mention and never contact. Turned down, a person is not offered
 * again until [textId] changes; so keep this in the composition and hide it with [visible]. [fits] says whether the box
 * can hold a text: a link that doesn't fit is not offered. [shown] is the name shown for each handle.
 */
@Composable
internal fun NameLinks(
    field: TextFieldState,
    people: List<PersonSummary>,
    textId: Int,
    visible: Boolean,
    fits: (CharSequence) -> Boolean,
    shown: Map<String, String> = emptyMap(),
) {
    var turnedDown by rememberSaveable(textId) { mutableStateOf(emptyList<Long>()) }
    val finder = remember(people) { NameFinder(people) }
    if (!visible) return
    val text = field.text.toString()
    val offer = remember(text, finder, shown, turnedDown) {
        finder.unlinked(text, shown).firstNotNullOfOrNull { name ->
            name.people.filter { it.id !in turnedDown && name.linkedIn(text, it) != null }.takeIf { it.isNotEmpty() }?.let { name.copy(people = it) }
        }
    } ?: return
    // Only this one name is tried against the budget: trying each in a long text would copy it every time.
    val fitting = offer.people.filter { fits(text.withLink(offer, it)) }
    if (fitting.isEmpty()) return
    val found = offer.copy(people = fitting)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            for (person in found.people) {
                // The text this offer was made for: after a keystroke in between, the tap does nothing and the offer is made anew.
                TextButton(onClick = { if (field.text.toString() == text && fits(text.withLink(found, person))) field.link(found, person) }) {
                    val name = person.displayName
                    val several = found.people.size > 1
                    Text(if (several) stringResource(Res.string.link_name_which, name, person.handle) else stringResource(Res.string.link_name, name))
                }
            }
        }
        val dismiss = stringResource(Res.string.link_name_dismiss, found.people.singleOrNull()?.displayName ?: text.substring(found.start, found.end))
        IconButton(onClick = { turnedDown = turnedDown + found.people.map { it.id } }) { Icon(AppIcons.Close, contentDescription = dismiss) }
    }
}

/** At the end of the text a space, so the next word doesn't become part of the handle. */
private fun handleFor(text: CharSequence, name: FoundName, person: PersonSummary) =
    "@${name.handleFor(person, text.toString())}" + if (name.end == text.length) " " else ""

private fun String.withLink(name: FoundName, person: PersonSummary) = replaceRange(name.start, name.end, handleFor(this, name, person))

/** Puts [person]'s handle over [name], and leaves the cursor where the writer had it. */
private fun TextFieldState.link(name: FoundName, person: PersonSummary) {
    val handle = handleFor(text, name, person)
    val cursor = selection.max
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
