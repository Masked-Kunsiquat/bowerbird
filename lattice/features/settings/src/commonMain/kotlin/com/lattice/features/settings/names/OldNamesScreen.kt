package com.lattice.features.settings.names

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lattice.core.data.repository.NameInEntry
import com.lattice.core.data.repository.NamedPerson
import com.lattice.core.ui.components.EmptyState
import com.lattice.core.ui.components.SubPageScaffold
import com.lattice.core.ui.icons.LatticeIcons
import com.lattice.core.ui.text.formatShortDate
import com.lattice.core.ui.text.resolve
import com.lattice.core.ui.text.tokenText
import com.lattice.core.ui.theme.Spacing
import com.lattice.features.settings.Muted
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.old_names_about
import com.lattice.features.settings.resources.old_names_count
import com.lattice.features.settings.resources.old_names_link
import com.lattice.features.settings.resources.old_names_link_none
import com.lattice.features.settings.resources.old_names_none
import com.lattice.features.settings.resources.old_names_not_them
import com.lattice.features.settings.resources.old_names_person_about
import com.lattice.features.settings.resources.old_names_person_none
import com.lattice.features.settings.resources.old_names_read_failed
import com.lattice.features.settings.resources.old_names_title
import com.lattice.features.settings.resources.tracker_undo
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** "Find people in old entries" (#48): everyone an entry names without a link. */
@Composable
fun OldNamesScreen(onPerson: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: OldNamesViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OldNamesContent(state, onPerson, onBack, modifier)
}

@Composable
internal fun OldNamesContent(state: OldNamesUiState, onPerson: (Long) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SubPageScaffold(title = stringResource(Res.string.old_names_title), onBack = onBack, modifier = modifier) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.item),
        ) {
            val people = state.people
            when {
                state.failed -> item { EmptyState(stringResource(Res.string.old_names_read_failed)) }

                people == null -> Unit

                people.isEmpty() -> item { EmptyState(stringResource(Res.string.old_names_none)) }

                else -> {
                    item { Muted(stringResource(Res.string.old_names_about)) }
                    items(people, key = { it.person.id }) { PersonRow(it) { onPerson(it.person.id) } }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(named: NamedPerson, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().testTag("old-names-${named.person.id}").clickable(role = Role.Button, onClick = onClick).padding(vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(named.person.displayName, style = MaterialTheme.typography.titleMedium)
            Muted(pluralStringResource(Res.plurals.old_names_count, named.entries.size, named.entries.size))
        }
        Icon(LatticeIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The entries that may name [personId]. */
@Composable
fun PersonOldNamesScreen(
    personId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonOldNamesViewModel = koinViewModel { parametersOf(personId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PersonOldNamesContent(state, viewModel, onBack, modifier)
}

@Composable
internal fun PersonOldNamesContent(state: PersonOldNamesUiState, actions: PersonOldNamesActions, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice
    LaunchedEffect(notice?.id) {
        if (notice == null) return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = notice.text.resolve(),
            actionLabel = if (notice.canUndo) getString(Res.string.tracker_undo) else null,
            duration = if (notice.canUndo) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) actions.undo(notice.id) else actions.noticeShown(notice.id)
    }
    val name = state.person?.displayName.orEmpty()
    val entries = state.entries
    SubPageScaffold(
        title = name,
        onBack = onBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (!entries.isNullOrEmpty()) Buttons(name, state.ticked.size, enabled = state.ticked.isNotEmpty() && !state.working, actions) },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.item),
        ) {
            when {
                state.failed -> item { EmptyState(stringResource(Res.string.old_names_read_failed)) }

                entries == null -> Unit

                entries.isEmpty() -> item { EmptyState(stringResource(Res.string.old_names_person_none, name)) }

                else -> {
                    item { Muted(stringResource(Res.string.old_names_person_about, name)) }
                    items(entries, key = { it.entryId }) { entry ->
                        EntryRow(entry, state.today, ticked = entry.entryId in state.ticked, enabled = !state.working) { actions.tick(entry.entryId, it) }
                    }
                }
            }
        }
    }
}

/** One checkbox, read as its date and sentence. */
@Composable
private fun EntryRow(entry: NameInEntry, today: LocalDate, ticked: Boolean, enabled: Boolean, onTick: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("old-name-${entry.entryId}")
            .toggleable(value = ticked, enabled = enabled, role = Role.Checkbox, onValueChange = onTick)
            .padding(vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = ticked, onCheckedChange = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Muted(formatShortDate(entry.date, today))
            Text(tokenText(entry.sentence, emptyList(), listOf(entry.name)), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Buttons(name: String, count: Int, enabled: Boolean, actions: PersonOldNamesActions) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            Button(onClick = actions::link, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("old-names-link")) {
                Text(if (count == 0) stringResource(Res.string.old_names_link_none) else pluralStringResource(Res.plurals.old_names_link, count, count))
            }
            OutlinedButton(onClick = actions::turnDown, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("old-names-not-them")) {
                Text(stringResource(Res.string.old_names_not_them, name))
            }
        }
    }
}
