package com.lattice.features.settings.names

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lattice.core.data.repository.NameInEntry
import com.lattice.core.ui.components.PersonFace
import com.lattice.core.ui.text.formatShortDate
import com.lattice.core.ui.text.tokenText
import com.lattice.features.settings.Muted
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.ignored_names_count
import com.lattice.features.settings.resources.ignored_names_title
import com.lattice.features.settings.resources.old_names_about
import com.lattice.features.settings.resources.old_names_added
import com.lattice.features.settings.resources.old_names_count
import com.lattice.features.settings.resources.old_names_deselect_all
import com.lattice.features.settings.resources.old_names_link
import com.lattice.features.settings.resources.old_names_link_none
import com.lattice.features.settings.resources.old_names_none
import com.lattice.features.settings.resources.old_names_not_added
import com.lattice.features.settings.resources.old_names_not_them
import com.lattice.features.settings.resources.old_names_person_about
import com.lattice.features.settings.resources.old_names_person_none
import com.lattice.features.settings.resources.old_names_quote
import com.lattice.features.settings.resources.old_names_read_failed
import com.lattice.features.settings.resources.old_names_select_all
import com.lattice.features.settings.resources.old_names_title
import com.lattice.features.settings.resources.tracker_undo
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import shared.ui.components.CardBottom
import shared.ui.components.CardEdge
import shared.ui.components.CardTop
import shared.ui.components.EmptyState
import shared.ui.components.SettingRow
import shared.ui.components.SubPageScaffold
import shared.ui.components.cardPart
import shared.ui.text.resolve
import shared.ui.theme.Spacing

/** "Find people in old entries" (#48): everyone an entry names without a link. */
@Composable
fun OldNamesScreen(
    onPerson: (Long) -> Unit,
    onName: (String) -> Unit,
    onIgnored: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OldNamesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OldNamesContent(state, onPerson, onName, onIgnored, onBack, modifier)
}

@Composable
internal fun OldNamesContent(
    state: OldNamesUiState,
    onPerson: (Long) -> Unit,
    onName: (String) -> Unit,
    onIgnored: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubPageScaffold(title = stringResource(Res.string.old_names_title), onBack = onBack, modifier = modifier) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Spacing.screen),
        ) {
            val people = state.people
            when {
                state.failed -> item { EmptyState(stringResource(Res.string.old_names_read_failed)) }

                people == null -> Unit

                people.isEmpty() && state.unknown.isEmpty() -> item { EmptyState(stringResource(Res.string.old_names_none)) }

                else -> {
                    item { Muted(stringResource(Res.string.old_names_about), Modifier.padding(bottom = Spacing.item)) }
                    if (people.isNotEmpty()) {
                        card(Res.string.old_names_added, people, key = { it.person.id }) { named ->
                            NameRow(named.person.displayName, named.entries, "old-names-${named.person.id}", onClick = { onPerson(named.person.id) }) {
                                PersonFace(named.person.displayName, named.person.id, size = FaceSize)
                            }
                        }
                    }
                    if (state.unknown.isNotEmpty()) {
                        card(Res.string.old_names_not_added, state.unknown, key = { it.name }) { found ->
                            NameRow(found.name, found.entries, "new-name-${found.name}", onClick = { onName(found.name) }) { NobodyFace() }
                        }
                    }
                }
            }
            if (!state.failed && state.ignored > 0) {
                item("ignored") {
                    SettingRow(
                        stringResource(Res.string.ignored_names_title),
                        Modifier.testTag("ignored-names"),
                        summary = pluralStringResource(Res.plurals.ignored_names_count, state.ignored, state.ignored),
                        onClick = onIgnored,
                    )
                }
            }
        }
    }
}

/** [rows] as lazy items that read as one card, with a line between them. */
private fun <T> LazyListScope.card(title: StringResource, rows: List<T>, key: (T) -> Any, row: @Composable (T) -> Unit) {
    item("top-${title.key}") { CardTop(stringResource(title)) }
    itemsIndexed(rows, key = { _, it -> key(it) }) { index, it ->
        Column(Modifier.fillMaxWidth().cardPart(CardEdge.Middle).padding(horizontal = Spacing.screen)) {
            if (index > 0) HorizontalDivider()
            row(it)
        }
    }
    item("bottom-${title.key}") { CardBottom(Modifier.padding(bottom = Spacing.item)) }
}

/** A name with its newest sentence and in how many entries it is. */
@Composable
private fun NameRow(name: String, entries: List<NameInEntry>, tag: String, onClick: () -> Unit, face: @Composable () -> Unit) {
    val count = pluralStringResource(Res.plurals.old_names_count, entries.size, entries.size)
    Row(
        Modifier.fillMaxWidth().testTag(tag).clickable(role = Role.Button, onClick = onClick).padding(vertical = Spacing.item),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        face()
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.old_names_quote, entries.first().sentence),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text("${entries.size}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(count) })
    }
}

private val FaceSize = 40.dp

/** Where a person has their face: a dashed circle, decorative. */
@Composable
private fun NobodyFace() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.size(FaceSize).clearAndSetSemantics { hideFromAccessibility() }.drawBehind {
            val stroke = 1.5.dp.toPx()
            val dash = 3.dp.toPx()
            drawCircle(color, size.minDimension / 2 - stroke, style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
        },
        contentAlignment = Alignment.Center,
    ) { Text(NOBODY, color = color, style = MaterialTheme.typography.titleMedium) }
}

private const val NOBODY = "?"

/** The entries that may name [personId], ticked at first where they say [ticked]. */
@Composable
fun PersonOldNamesScreen(
    personId: Long,
    ticked: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonOldNamesViewModel = koinViewModel { parametersOf(personId, ticked) },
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
                    item {
                        val all = state.ticked.size == entries.size
                        TextButton(onClick = { actions.tickAll(!all) }, enabled = !state.working, modifier = Modifier.testTag("old-names-all")) {
                            Text(stringResource(if (all) Res.string.old_names_deselect_all else Res.string.old_names_select_all))
                        }
                    }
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
