package com.lattice.features.people.page

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lattice.core.data.db.GiftStatus
import com.lattice.core.data.insights.PersonLine
import com.lattice.core.data.search.PersonFilter
import com.lattice.core.data.search.SearchFilter
import com.lattice.core.ui.components.LocalPersonPhotos
import com.lattice.features.people.DialogSaves
import com.lattice.features.people.EditError
import com.lattice.features.people.PersonEditDialog
import com.lattice.features.people.PersonUiState
import com.lattice.features.people.rememberDialogSession
import com.lattice.features.people.resources.Res
import com.lattice.features.people.resources.delete
import com.lattice.features.people.resources.edit
import com.lattice.features.people.resources.menu_add_gift
import com.lattice.features.people.resources.menu_add_link
import com.lattice.features.people.resources.menu_stay_in_touch
import com.lattice.features.people.resources.nickname_found
import com.lattice.features.people.resources.nickname_look
import com.lattice.features.people.resources.person_archive
import com.lattice.features.people.resources.person_delete_text
import com.lattice.features.people.resources.person_delete_title
import com.lattice.features.people.resources.person_edit
import com.lattice.features.people.resources.person_mentioned_empty
import com.lattice.features.people.resources.person_more
import com.lattice.features.people.resources.person_see_all
import com.lattice.features.people.resources.person_tab_mentioned
import com.lattice.features.people.resources.person_tab_with
import com.lattice.features.people.resources.person_unarchive
import com.lattice.features.people.resources.person_with_empty
import com.lattice.features.people.resources.photo_add
import com.lattice.features.people.resources.photo_remove
import com.lattice.features.people.resources.photo_remove_confirm
import com.lattice.features.people.resources.photo_remove_text
import com.lattice.features.people.resources.photo_remove_title
import com.lattice.features.people.resources.photo_replace
import com.lattice.features.people.resources.photo_view
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.ConfirmDialog
import shared.ui.components.ShowMessage
import shared.ui.components.SubPageScaffold
import shared.ui.icons.AppIcons
import shared.ui.text.UiText
import shared.ui.text.text
import shared.ui.theme.Spacing

/**
 * What the person page can do. [PersonViewModel][com.lattice.features.people.PersonViewModel]
 * implements it; tests pass a recording fake. Every failure is reported through the ViewModel's
 * message. A dialog's save answers through `onDone`: `true` when it saved, `false` when it did not
 * (so a dialog stays open on a bad date, say, and only that dialog may try again, #139).
 */
interface PersonActions {
    /** Renames the person and makes [handle] primary. */
    fun save(name: String, handle: String, onDone: (saved: Boolean) -> Unit)
    fun clearEditError()
    fun setArchived(archived: Boolean)

    /** Deletes the person. */
    fun delete()

    /** Something the person is also called (#418). */
    fun addNickname(name: String, onDone: (saved: Boolean) -> Unit = {})

    /** The nickname with [handle] is [name] from now on. */
    fun changeNickname(handle: String, name: String, onDone: (saved: Boolean) -> Unit = {})
    fun removeNickname(handle: String)

    /** The line about older entries was shown, or its button tapped. */
    fun foundNicknameShown()

    fun addDetail(categoryId: Long, text: String, onDone: (saved: Boolean) -> Unit = {})
    fun editDetail(id: Long, text: String, categoryId: Long, onDone: (saved: Boolean) -> Unit = {})
    fun deleteDetail(id: Long)

    fun addDate(label: String, month: Int, day: Int, year: Int?, repeatsYearly: Boolean, headsUpDays: Int?, onDone: (saved: Boolean) -> Unit = {})
    fun editDate(id: Long, label: String, month: Int, day: Int, year: Int?, repeatsYearly: Boolean, headsUpDays: Int?, onDone: (saved: Boolean) -> Unit = {})
    fun deleteDate(id: Long)

    fun addGift(text: String, occasion: String?, onDone: (saved: Boolean) -> Unit = {})

    /** The row dialog's save: text, occasion, status and both dates as shown, in one write. */
    fun editGift(
        id: Long,
        text: String,
        occasion: String?,
        status: GiftStatus,
        boughtOn: LocalDate?,
        givenOn: LocalDate?,
        onDone: (saved: Boolean) -> Unit = {},
    )
    fun setGiftStatus(id: Long, status: GiftStatus)
    fun deleteGift(id: Long)

    /** Up to three gifts already given to this person, for the add-gift hint. */
    suspend fun givenBefore(): List<String>

    /** Replaces the person's labels with exactly [labelIds]. */
    fun setLabels(labelIds: Set<Long>, onDone: (saved: Boolean) -> Unit = {})

    /** Links [otherId]: [otherIs] is what they are to this person, [personIsToOther] the reverse. */
    fun link(otherId: Long, otherIs: String, personIsToOther: String, onDone: (saved: Boolean) -> Unit = {})
    fun editLink(linkId: Long, otherIs: String, personIsToOther: String, onDone: (saved: Boolean) -> Unit = {})
    fun unlink(linkId: Long)

    /** Every [weeks] weeks (1–52), or null for off. */
    fun setStayInTouch(weeks: Int?, onDone: (saved: Boolean) -> Unit = {})
}

/** How many entries each tab shows before "See all N in search" (#129): the last few times. */
internal const val PREVIEW = 5

/** "See all 56 in search ›": the rest of a tab, in search with the person filter. */
@Composable
private fun SeeAllRow(count: Int, tag: String, onClick: () -> Unit) {
    Row(
        // A button to TalkBack, and a full 48 dp touch target.
        Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(Res.plurals.person_see_all, count, count),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

/**
 * The stateless person page (#129): the profile header, the stat tiles, the About card, Gift ideas
 * and Stay in touch (each only when it has something), then the With / Mentioned tabs, each showing
 * its newest [PREVIEW] entries and "See all N in search" ([onSearch]) when there are more.
 * [message] is a failure to show: inside the open dialog if there is one, else as a snackbar;
 * [onMessageShown] clears it. [today] stamps gift dates in the gift dialog as the repository would.
 * [onManageLabels] and [onManageCategories] open the labels and categories screens. [onPickPhoto] is
 * null where the platform has no photo picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonContent(
    state: PersonUiState,
    actions: PersonActions,
    today: LocalDate,
    editError: EditError?,
    message: UiText?,
    onMessageShown: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onManageLabels: () -> Unit = {},
    onManageCategories: () -> Unit = {},
    dialogSaves: DialogSaves = remember { DialogSaves() },
    moodLine: PersonLine = PersonLine.None,
    onSearch: (SearchFilter) -> Unit = {},
    onViewPhoto: () -> Unit = {},
    onPickPhoto: (() -> Unit)? = null,
    onRemovePhoto: () -> Unit = {},
    onOldNames: () -> Unit = {},
) {
    val messageText = message?.text()
    val page = state.page
    val memory = state.memory
    val relationships = state.relationships
    val snackbar = remember { SnackbarHostState() }

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmRemovePhoto by rememberSaveable { mutableStateOf(false) }
    // The person's photo (#128) comes from the app, so no screen's own state carries it.
    val hasPhoto = page != null && LocalPersonPhotos.current.containsKey(page.person.id)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val cardPadding = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.tight)
    // Saveable (as kind and id), so a rotation keeps the dialog and what was typed in it.
    var dialog by rememberSaveable(stateSaver = memoryDialogSaver(state)) { mutableStateOf<MemoryDialog?>(null) }

    ShowMessage(snackbar, messageText, onMessageShown, inDialog = dialog != null)
    ShowMessage(
        snackbar,
        state.foundNickname?.let { pluralStringResource(Res.plurals.nickname_found, it.entries, it.name, it.entries) },
        onShown = actions::foundNicknameShown,
        inDialog = dialog != null || editing || confirmDelete || confirmRemovePhoto,
        action = stringResource(Res.string.nickname_look),
        onAction = {
            actions.foundNicknameShown()
            onOldNames()
        },
        key = state.foundNickname,
    )

    val dialogs = rememberDialogSession(
        dialogSaves,
        onMessageShown,
        hide = {
            dialog = null
            editing = false
        },
    )

    fun openDialog(d: MemoryDialog) = dialogs.open { dialog = d }

    /** The rename dialog is one more dialog, so its save closes it even after a rotation (#141). */
    fun openRename() {
        actions.clearEditError()
        dialogs.open { editing = true }
    }

    SubPageScaffold(
        modifier = modifier,
        title = page?.person?.displayName.orEmpty(),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        actions = {
            if (page != null) {
                IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.More, contentDescription = stringResource(Res.string.person_more)) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(Res.string.edit)) }, onClick = {
                        menuOpen = false
                        openRename()
                    })
                    DropdownMenuItem(
                        text = { Text(if (page.person.archived) stringResource(Res.string.person_unarchive) else stringResource(Res.string.person_archive)) },
                        onClick = {
                            menuOpen = false
                            actions.setArchived(!page.person.archived)
                        },
                    )
                    if (hasPhoto) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.photo_view)) },
                            onClick = {
                                menuOpen = false
                                onViewPhoto()
                            },
                            modifier = Modifier.testTag("menu-photo-view"),
                        )
                    }
                    if (onPickPhoto != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (hasPhoto) Res.string.photo_replace else Res.string.photo_add)) },
                            onClick = {
                                menuOpen = false
                                onPickPhoto()
                            },
                            modifier = Modifier.testTag("menu-photo-pick"),
                        )
                    }
                    if (hasPhoto) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.photo_remove)) },
                            onClick = {
                                menuOpen = false
                                confirmRemovePhoto = true
                            },
                            modifier = Modifier.testTag("menu-photo-remove"),
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.menu_add_gift)) },
                        onClick = {
                            menuOpen = false
                            openDialog(MemoryDialog.AddGift)
                        },
                        modifier = Modifier.testTag("menu-add-gift"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.menu_add_link)) },
                        onClick = {
                            menuOpen = false
                            openDialog(MemoryDialog.AddLink)
                        },
                        modifier = Modifier.testTag("menu-add-link"),
                    )
                    if (state.stayInTouch == null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.menu_stay_in_touch)) },
                            onClick = {
                                menuOpen = false
                                openDialog(MemoryDialog.StayInTouch)
                            },
                            modifier = Modifier.testTag("menu-stay-in-touch"),
                        )
                    }
                    DropdownMenuItem(text = { Text(stringResource(Res.string.delete)) }, onClick = {
                        menuOpen = false
                        confirmDelete = true
                    })
                }
            }
        },
    ) { padding ->
        if (page != null) {
            val items = if (tab == 0) page.withHistory else page.mentionedIn
            val hasGifts = memory != null && (memory.openGifts.isNotEmpty() || memory.giftHistory.isNotEmpty())
            // The items above the tabs: header, tiles, then each card that is shown.
            val tabsIndex = 2 + listOf(memory != null, hasGifts, state.stayInTouch != null).count { it }
            val showWith = {
                tab = 0
                scope.launch { listState.animateScrollToItem(tabsIndex) }
                Unit
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.padding(padding).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "header") {
                    ProfileHeader(
                        page,
                        labels = relationships?.labels.orEmpty(),
                        links = relationships?.links.orEmpty(),
                        onLabels = { openDialog(MemoryDialog.Labels) },
                        onOpenPerson = onOpenPerson,
                        onEditLink = { openDialog(MemoryDialog.EditLink(it)) },
                        onUnlink = { openDialog(MemoryDialog.Unlink(it)) },
                        face = FaceActions(
                            hasPhoto = hasPhoto,
                            canPick = onPickPhoto != null,
                            onPick = { onPickPhoto?.invoke() },
                            onView = onViewPhoto,
                            onRemove = { confirmRemovePhoto = true },
                        ),
                    )
                }
                item(key = "tiles") { StatTiles(page, today, moodLine, onWith = showWith) }
                if (memory != null) {
                    item(key = "about") {
                        AboutCard(
                            dates = memory.dates,
                            categories = memory.categories,
                            today = today,
                            nicknames = page.nicknames,
                            onAddNickname = { openDialog(MemoryDialog.AddNickname) },
                            onEditNickname = { openDialog(MemoryDialog.EditNickname(it)) },
                            onAddDate = { openDialog(MemoryDialog.AddDate) },
                            onAddDetail = { openDialog(MemoryDialog.AddDetail(it)) },
                            onAddGift = { openDialog(MemoryDialog.AddGift) },
                            onManageCategories = onManageCategories,
                            onEditDate = { openDialog(MemoryDialog.EditDate(it)) },
                            onEditDetail = { openDialog(MemoryDialog.EditDetail(it)) },
                            onOpenEntry = onOpenEntry,
                            modifier = cardPadding,
                        )
                    }
                    if (hasGifts) {
                        item(key = "gifts") {
                            GiftsCard(
                                open = memory.openGifts,
                                given = memory.giftHistory,
                                today = today,
                                onAdd = { openDialog(MemoryDialog.AddGift) },
                                onEdit = { openDialog(MemoryDialog.EditGift(it)) },
                                onStep = actions::setGiftStatus,
                                modifier = cardPadding,
                            )
                        }
                    }
                }
                state.stayInTouch?.let { view ->
                    item(key = "stay-in-touch") { StayInTouchCard(view, today, onEdit = { openDialog(MemoryDialog.StayInTouch) }, modifier = cardPadding) }
                }
                item(key = "tabs") {
                    SecondaryTabRow(selectedTabIndex = tab, modifier = Modifier.testTag("section-tabs")) {
                        Tab(selected = tab == 0, onClick = {
                            tab = 0
                        }, text = { Text(pluralStringResource(Res.plurals.person_tab_with, page.withHistory.size, page.withHistory.size)) })
                        Tab(selected = tab == 1, onClick = {
                            tab = 1
                        }, text = { Text(pluralStringResource(Res.plurals.person_tab_mentioned, page.mentionedIn.size, page.mentionedIn.size)) })
                    }
                }
                if (items.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            if (tab == 0) stringResource(Res.string.person_with_empty) else stringResource(Res.string.person_mentioned_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                items(items.take(PREVIEW), key = { "$tab-${it.id}" }) { TimelineRow(it, today, state.names) { onOpenEntry(it.id) } }
                if (items.size > PREVIEW) {
                    item(key = "see-all-$tab") {
                        val how = if (tab == 0) PersonFilter.How.WITH else PersonFilter.How.MENTIONED
                        SeeAllRow(
                            count = items.size,
                            tag = if (tab == 0) "see-all-with" else "see-all-mentioned",
                            onClick = { onSearch(SearchFilter(people = listOf(PersonFilter(page.person.id, how)))) },
                        )
                    }
                }
            }
        }
    }

    val name = page?.person?.displayName.orEmpty()
    MemoryDialogs(
        dialog,
        dialogs,
        state,
        actions,
        today,
        error = messageText,
        onOpenEntry = onOpenEntry,
        onManageLabels = onManageLabels,
    )

    if (editing && page != null) {
        PersonEditDialog(
            title = stringResource(Res.string.person_edit),
            initialName = page.person.displayName,
            initialHandle = page.handles.firstOrNull()?.handle.orEmpty(),
            error = editError,
            onChange = actions::clearEditError,
            saving = dialogs.saving,
            onSave = { newName, handle -> dialogs.save { done -> actions.save(newName, handle, done) } },
            onDismiss = dialogs::close,
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(Res.string.person_delete_title, name),
            text = stringResource(Res.string.person_delete_text),
            confirmText = stringResource(Res.string.delete),
            onConfirm = {
                confirmDelete = false
                actions.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmRemovePhoto) {
        ConfirmDialog(
            title = stringResource(Res.string.photo_remove_title, name),
            text = stringResource(Res.string.photo_remove_text),
            confirmText = stringResource(Res.string.photo_remove_confirm),
            onConfirm = {
                confirmRemovePhoto = false
                onRemovePhoto()
            },
            onDismiss = { confirmRemovePhoto = false },
        )
    }
}
