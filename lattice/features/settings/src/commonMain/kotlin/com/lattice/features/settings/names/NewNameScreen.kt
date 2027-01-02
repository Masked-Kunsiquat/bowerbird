package com.lattice.features.settings.names

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.ui.text.formatShortDate
import com.lattice.core.ui.text.tokenText
import com.lattice.features.settings.Muted
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.new_name_about
import com.lattice.features.settings.resources.new_name_add
import com.lattice.features.settings.resources.new_name_cancel
import com.lattice.features.settings.resources.new_name_find
import com.lattice.features.settings.resources.new_name_nickname
import com.lattice.features.settings.resources.new_name_nobody
import com.lattice.features.settings.resources.new_name_not_a_person
import com.lattice.features.settings.resources.new_name_who
import com.lattice.features.settings.resources.old_names_person_none
import com.lattice.features.settings.resources.old_names_read_failed
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import shared.ui.components.EmptyState
import shared.ui.components.SettingRow
import shared.ui.components.ShowMessage
import shared.ui.components.SubPageScaffold
import shared.ui.text.text
import shared.ui.theme.Spacing

/** Who is [name]? [onPerson] once the owner said who, [onBack] once it is nobody. */
@Composable
fun NewNameScreen(
    name: String,
    onPerson: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NewNameViewModel = koinViewModel { parametersOf(name) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        when (val done = state.done) {
            is NewNameDone.Person -> onPerson(done.personId)
            NewNameDone.Ignored -> onBack()
            null -> Unit
        }
    }
    NewNameContent(state, viewModel, onBack, modifier)
}

@Composable
internal fun NewNameContent(state: NewNameUiState, actions: NewNameActions, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val snackbar = remember { SnackbarHostState() }
    ShowMessage(snackbar, state.message?.text(), onShown = actions::messageShown)
    var choosing by rememberSaveable { mutableStateOf(false) }
    // Once it is somebody, the name is no longer an unknown one: the page keeps what it showed until it is gone.
    var shown by remember { mutableStateOf(state.entries) }
    if (state.done == null && !state.working) shown = state.entries
    val entries = shown
    SubPageScaffold(
        title = state.name,
        onBack = onBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (!entries.isNullOrEmpty() && !state.failed) Buttons(state, actions, onChoose = { choosing = true }) },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.screen),
        ) {
            when {
                state.failed -> item { EmptyState(stringResource(Res.string.old_names_read_failed)) }

                entries == null -> Unit

                entries.isEmpty() -> item { EmptyState(stringResource(Res.string.old_names_person_none, state.name)) }

                else -> {
                    item { Muted(pluralStringResource(Res.plurals.new_name_about, entries.size, entries.size)) }
                    items(entries, key = { it.entryId }) { entry ->
                        Column(Modifier.fillMaxWidth()) {
                            Muted(formatShortDate(entry.date, state.today))
                            Text(tokenText(entry.sentence, emptyList(), listOf(entry.name)), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
    if (choosing) {
        WhoDialog(state.name, state.people, onDismiss = { choosing = false }) {
            choosing = false
            actions.nicknameFor(it)
        }
    }
}

@Composable
private fun Buttons(state: NewNameUiState, actions: NewNameActions, onChoose: () -> Unit) {
    val enabled = !state.working
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            Button(onClick = actions::add, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("new-name-add")) {
                Text(stringResource(Res.string.new_name_add, state.name))
            }
            if (state.people.isNotEmpty()) {
                OutlinedButton(onClick = onChoose, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("new-name-nickname")) {
                    Text(stringResource(Res.string.new_name_nickname))
                }
            }
            TextButton(onClick = actions::ignore, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("new-name-ignore")) {
                Text(stringResource(Res.string.new_name_not_a_person))
            }
        }
    }
}

@Composable
private fun WhoDialog(name: String, people: List<PersonSummary>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val found = people.filter { it.isFoundBy(typed.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.new_name_who, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
                OutlinedTextField(
                    typed,
                    onValueChange = { typed = it },
                    label = { Text(stringResource(Res.string.new_name_find)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("who-find"),
                )
                if (found.isEmpty()) {
                    Muted(stringResource(Res.string.new_name_nobody))
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(found, key = { it.id }) { person ->
                            SettingRow(person.displayName, Modifier.testTag("who-${person.id}"), summary = "@${person.handle}", onClick = {
                                onPick(person.id)
                            }, trailing = null)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.new_name_cancel)) } },
    )
}

private fun PersonSummary.isFoundBy(typed: String) =
    displayName.contains(typed, ignoreCase = true) || handle.contains(typed.removePrefix("@"), ignoreCase = true) ||
        nicknames.any { it.name.contains(typed, ignoreCase = true) }
