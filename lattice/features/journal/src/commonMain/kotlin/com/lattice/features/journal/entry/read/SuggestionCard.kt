package com.lattice.features.journal.entry.read

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.lattice.core.ai.GroundedSuggestion
import com.lattice.core.data.model.PersonDate
import com.lattice.core.data.reminders.DateMath
import com.lattice.core.data.reminders.FoundDate
import com.lattice.core.data.util.InputProblem
import com.lattice.core.ui.components.DateDialog
import com.lattice.core.ui.icons.LatticeIcons
import com.lattice.core.ui.text.formatMonthDay
import com.lattice.core.ui.text.text
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.edit
import com.lattice.features.journal.resources.save
import com.lattice.features.journal.resources.suggestion_date_once
import com.lattice.features.journal.resources.suggestion_date_yearly
import com.lattice.features.journal.resources.suggestion_dismiss
import com.lattice.features.journal.resources.suggestion_no_reminder
import com.lattice.features.journal.resources.suggestion_pick_category
import com.lattice.features.journal.resources.suggestion_reminder_before
import com.lattice.features.journal.resources.suggestion_reminder_same_day
import com.lattice.features.journal.resources.suggestions_dismiss
import com.lattice.features.journal.resources.suggestions_for
import com.lattice.features.journal.resources.suggestions_loading
import com.lattice.features.journal.resources.suggestions_title
import com.lattice.features.journal.resources.try_again
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the card's buttons do; the read view passes the ViewModel's functions. */
internal class SuggestionCardActions(
    val onSave: (personId: Long, suggestion: GroundedSuggestion, text: String, target: SaveTarget) -> Unit,
    val onDismiss: (personId: Long, suggestion: GroundedSuggestion) -> Unit,
    val onDismissCard: () -> Unit,
    val onTryAgain: () -> Unit,
    val onSaveDate: (personId: Long, suggestion: DateSuggestion, edited: DateSuggestion) -> Unit = { _, _, _ -> },
    val onDismissDate: (personId: Long, suggestion: DateSuggestion) -> Unit = { _, _ -> },
)

/**
 * The Find details card. Nothing on it is saved until Save is tapped. [targets] are what a row
 * can switch to (the categories, then the gift-idea target).
 */
@Composable
internal fun SuggestionCard(
    state: SuggestionCardState,
    targets: List<SaveTarget>,
    actions: SuggestionCardActions,
    modifier: Modifier = Modifier,
) {
    if (state == SuggestionCardState.Hidden) return
    Card(modifier = modifier.fillMaxWidth().testTag("suggestion-card")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val dismissAll = stringResource(Res.string.suggestions_dismiss)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.suggestions_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = actions.onDismissCard, modifier = Modifier.testTag("suggestion-card-dismiss")) {
                    Icon(LatticeIcons.Close, contentDescription = dismissAll)
                }
            }
            when (state) {
                SuggestionCardState.Hidden -> Unit

                SuggestionCardState.Loading -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                    Text(stringResource(Res.string.suggestions_loading))
                }

                is SuggestionCardState.Failed -> {
                    Text(state.message.text(), modifier = Modifier.testTag("suggestion-error"))
                    TextButton(onClick = actions.onTryAgain) { Text(stringResource(Res.string.try_again)) }
                }

                is SuggestionCardState.Ready -> state.perPerson.forEach { group ->
                    key(group.person.id) {
                        Text(stringResource(Res.string.suggestions_for, group.person.displayName), style = MaterialTheme.typography.labelLarge)
                        group.dates.forEach { date ->
                            key(date) { DateRow(group.person.id, date, actions) }
                        }
                        group.items.forEach { item ->
                            key(item.sentenceIndex, item.text) {
                                SuggestionRow(group.person.id, item, state.chosen[group.person.id to item], targets, actions)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionRow(
    personId: Long,
    item: GroundedSuggestion,
    chosen: SaveTarget?,
    targets: List<SaveTarget>,
    actions: SuggestionCardActions,
) {
    // The row's draft survives recreation (rotation): saved per person and suggestion, the target
    // by its key (never the object), and looked up again in [targets].
    var targetKey by rememberSaveable(personId, item) {
        mutableStateOf((chosen ?: defaultTarget(item.category, targets))?.saveKey)
    }
    val target = targetKey?.let { k -> targets.firstOrNull { it.saveKey == k } }
    var editing by rememberSaveable(personId, item) { mutableStateOf(false) }
    var text by rememberSaveable(personId, item) { mutableStateOf(item.text) }
    var choosing by remember(item) { mutableStateOf(false) }
    val tag = "suggestion-$personId-${item.sentenceIndex}-${item.text}"
    Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (editing) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.replace('\n', ' ') },
                modifier = Modifier.fillMaxWidth().testTag("$tag-field"),
                // A whole sentence: a long one wraps. A detail is one line, so a typed line break becomes a space.
                maxLines = 5,
            )
        } else {
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                AssistChip(
                    onClick = { choosing = true },
                    label = { Text(target?.label ?: item.category.ifEmpty { stringResource(Res.string.suggestion_pick_category) }) },
                    modifier = Modifier.testTag("$tag-category"),
                )
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    targets.forEach { t ->
                        DropdownMenuItem(text = { Text(t.label) }, onClick = {
                            targetKey = t.saveKey
                            choosing = false
                        })
                    }
                }
            }
            TextButton(
                onClick = { target?.let { actions.onSave(personId, item, text, it) } },
                enabled = text.isNotBlank() && target != null,
                modifier = Modifier.testTag("$tag-save"),
            ) { Text(stringResource(Res.string.save)) }
            if (!editing) {
                TextButton(onClick = { editing = true }, modifier = Modifier.testTag("$tag-edit")) { Text(stringResource(Res.string.edit)) }
            }
            val dismissOne = stringResource(Res.string.suggestion_dismiss)
            IconButton(onClick = { actions.onDismiss(personId, item) }, modifier = Modifier.testTag("$tag-dismiss")) {
                Icon(LatticeIcons.Close, contentDescription = dismissOne)
            }
        }
    }
}

/** A date found in the text. Edit opens the same form as the person page, and its Save saves the date. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DateRow(personId: Long, item: DateSuggestion, actions: SuggestionCardActions) {
    var editing by rememberSaveable(personId, item) { mutableStateOf(false) }
    var problem by rememberSaveable(personId, item) { mutableStateOf<InputProblem?>(null) }
    val date = item.date
    val tag = "date-$personId-${item.sentenceIndex}-${date.month}-${date.day}"
    Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(item.text, style = MaterialTheme.typography.bodyMedium)
        Text(dateLine(date), style = MaterialTheme.typography.titleSmall)
        Text(reminderLine(item.headsUpDays), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                actions.onSaveDate(personId, item, item)
            }, modifier = Modifier.testTag("$tag-save")) { Text(stringResource(Res.string.save)) }
            TextButton(onClick = { editing = true }, modifier = Modifier.testTag("$tag-edit")) { Text(stringResource(Res.string.edit)) }
            val dismissOne = stringResource(Res.string.suggestion_dismiss)
            IconButton(onClick = { actions.onDismissDate(personId, item) }, modifier = Modifier.testTag("$tag-dismiss")) {
                Icon(LatticeIcons.Close, contentDescription = dismissOne)
            }
        }
    }
    if (editing) {
        DateDialog(
            initial = PersonDate(0, personId, date.label, date.month, date.day, date.year, date.repeatsYearly, item.headsUpDays),
            defaultMonth = date.month,
            error = problem?.text()?.text(),
            onSave = { label, month, day, year, yearly, headsUp ->
                problem = if (label.isBlank()) InputProblem.DATE_LABEL_BLANK else DateMath.dateProblem(month, day, year, yearly, headsUp)
                if (problem == null) {
                    editing = false
                    actions.onSaveDate(personId, item, item.copy(date = FoundDate(label.trim(), month, day, year, yearly), headsUpDays = headsUp))
                }
            },
            onDelete = null,
            onDismiss = {
                editing = false
                problem = null
            },
        )
    }
}

/** "Birthday · Mar 3 · every year". A one-time date always shows its year, which may be Lattice's own conclusion. */
@Composable
private fun dateLine(date: FoundDate): String {
    val monthDay = formatMonthDay(date.month, date.day)
    val day = date.year?.let { "$monthDay, $it" } ?: monthDay
    return stringResource(if (date.repeatsYearly) Res.string.suggestion_date_yearly else Res.string.suggestion_date_once, date.label, day)
}

@Composable
private fun reminderLine(headsUpDays: Int?): String = when (headsUpDays) {
    null -> stringResource(Res.string.suggestion_no_reminder)
    0 -> stringResource(Res.string.suggestion_reminder_same_day)
    else -> pluralStringResource(Res.plurals.suggestion_reminder_before, headsUpDays, headsUpDays)
}

/** A [SaveTarget] as a saveable value: the category id (positive), or -1 for the gift target. */
private val SaveTarget.saveKey: Long
    get() = when (this) {
        is SaveTarget.Category -> id
        SaveTarget.GiftIdea -> -1L
    }
