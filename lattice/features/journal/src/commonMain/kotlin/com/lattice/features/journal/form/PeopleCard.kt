package com.lattice.features.journal.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.lattice.features.journal.entry.ContactModeRow
import com.lattice.features.journal.entry.label
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.form_in_your_text
import com.lattice.features.journal.resources.form_others
import com.lattice.features.journal.resources.form_someone_else
import com.lattice.features.journal.resources.form_who_with
import com.lattice.features.journal.resources.form_with
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.SectionCard
import shared.ui.theme.Spacing

/**
 * "Who were you with?": the only part of the form that writes contact. People the text links have a row each, not
 * marked until one of its buttons or their name is tapped (#421). [onPickPeople] opens the people picker.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleCard(state: EntryFormUiState, actions: EntryFormActions, onPickPeople: () -> Unit) {
    SectionCard(title = stringResource(Res.string.form_who_with)) {
        val small = MaterialTheme.typography.bodySmall
        if (state.inText.isNotEmpty()) {
            Text(stringResource(Res.string.form_in_your_text), style = small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.inText.forEach { person ->
                val note = person.mode?.label() ?: if (person.selected) stringResource(Res.string.form_with) else null
                ContactModeRow(
                    personId = person.id,
                    name = person.name,
                    note = note,
                    mode = person.mode,
                    // One tap says both that and how; the same one again takes both back.
                    onMode = { if (it == person.mode) actions.unmarkWith(person.id) else actions.setMode(person.id, it) },
                    modifier = Modifier.testTag("in-text-${person.id}"),
                    nameModifier = Modifier.toggleable(person.selected, enabled = state.editable, role = Role.Checkbox) { actions.toggleWith(person.id) },
                    enabled = state.editable,
                )
            }
            Text(stringResource(Res.string.form_others), style = small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight), verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            state.people.forEach { person ->
                FilterChip(selected = person.selected, onClick = { actions.toggleWith(person.id) }, label = { Text(person.name) })
            }
            AssistChip(
                onClick = onPickPeople,
                enabled = state.editable,
                label = { Text(stringResource(Res.string.form_someone_else)) },
                modifier = Modifier.testTag("people-open-picker"),
            )
        }
        state.people.filter { it.selected }.forEach { person ->
            ContactModeRow(
                personId = person.id,
                name = person.name,
                note = person.mode?.label(),
                mode = person.mode,
                onMode = { actions.setMode(person.id, if (it == person.mode) null else it) },
                modifier = Modifier.testTag("with-${person.id}"),
                enabled = state.editable,
            )
        }
    }
}
