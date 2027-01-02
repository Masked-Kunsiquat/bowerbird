package com.lattice.features.people.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import com.lattice.core.data.model.Detail
import com.lattice.core.data.model.Gift
import com.lattice.core.data.model.Nickname
import com.lattice.core.data.model.PersonDate
import com.lattice.core.data.model.PersonLinkView
import com.lattice.core.ui.components.DateDialog
import com.lattice.features.people.DialogSession
import com.lattice.features.people.PersonUiState
import com.lattice.features.people.resources.Res
import com.lattice.features.people.resources.detail_add_to
import com.lattice.features.people.resources.detail_edit
import com.lattice.features.people.resources.unlink
import com.lattice.features.people.resources.unlink_text
import com.lattice.features.people.resources.unlink_title
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.ConfirmDialog

/** The open memory dialog, if any. */
internal sealed interface MemoryDialog {
    data class AddDetail(val categoryId: Long) : MemoryDialog
    data class EditDetail(val detail: Detail) : MemoryDialog
    data object AddNickname : MemoryDialog
    data class EditNickname(val nickname: Nickname) : MemoryDialog
    data object AddDate : MemoryDialog
    data class EditDate(val date: PersonDate) : MemoryDialog
    data object AddGift : MemoryDialog
    data class EditGift(val gift: Gift) : MemoryDialog
    data object Labels : MemoryDialog
    data object AddLink : MemoryDialog
    data class EditLink(val link: PersonLinkView) : MemoryDialog
    data class Unlink(val link: PersonLinkView) : MemoryDialog
    data object StayInTouch : MemoryDialog
}

/**
 * Keeps the open dialog across rotation as its kind and row id. On restore the row is looked up in
 * [state] again, so the dialog shows the current row; a row that is gone meanwhile closes it.
 */
internal fun memoryDialogSaver(state: PersonUiState): Saver<MemoryDialog?, Any> = Saver(
    save = { d ->
        when (d) {
            null -> null
            is MemoryDialog.AddDetail -> arrayListOf<Any>("AddDetail", d.categoryId)
            is MemoryDialog.EditDetail -> arrayListOf<Any>("EditDetail", d.detail.id)
            MemoryDialog.AddNickname -> arrayListOf<Any>("AddNickname")
            is MemoryDialog.EditNickname -> arrayListOf<Any>("EditNickname", d.nickname.handle)
            MemoryDialog.AddDate -> arrayListOf<Any>("AddDate")
            is MemoryDialog.EditDate -> arrayListOf<Any>("EditDate", d.date.id)
            MemoryDialog.AddGift -> arrayListOf<Any>("AddGift")
            is MemoryDialog.EditGift -> arrayListOf<Any>("EditGift", d.gift.id)
            MemoryDialog.Labels -> arrayListOf<Any>("Labels")
            MemoryDialog.AddLink -> arrayListOf<Any>("AddLink")
            is MemoryDialog.EditLink -> arrayListOf<Any>("EditLink", d.link.linkId)
            is MemoryDialog.Unlink -> arrayListOf<Any>("Unlink", d.link.linkId)
            MemoryDialog.StayInTouch -> arrayListOf<Any>("StayInTouch")
        }
    },
    restore = { saved ->
        val parts = saved as List<*>
        val id = parts.getOrNull(1) as? Long
        val memory = state.memory
        val links = state.relationships?.links.orEmpty()
        when (parts.firstOrNull()) {
            "AddDetail" -> id?.let { MemoryDialog.AddDetail(it) }
            "EditDetail" -> memory?.categories?.flatMap { it.details }?.firstOrNull { it.id == id }?.let { MemoryDialog.EditDetail(it) }
            "AddNickname" -> MemoryDialog.AddNickname
            "EditNickname" -> state.page?.nicknames?.firstOrNull { it.handle == parts.getOrNull(1) }?.let { MemoryDialog.EditNickname(it) }
            "AddDate" -> MemoryDialog.AddDate
            "EditDate" -> memory?.dates?.map { it.date }?.firstOrNull { it.id == id }?.let { MemoryDialog.EditDate(it) }
            "AddGift" -> MemoryDialog.AddGift
            "EditGift" -> memory?.let { it.openGifts + it.giftHistory }?.firstOrNull { it.id == id }?.let { MemoryDialog.EditGift(it) }
            "Labels" -> MemoryDialog.Labels
            "AddLink" -> MemoryDialog.AddLink
            "EditLink" -> links.firstOrNull { it.linkId == id }?.let { MemoryDialog.EditLink(it) }
            "Unlink" -> links.firstOrNull { it.linkId == id }?.let { MemoryDialog.Unlink(it) }
            "StayInTouch" -> MemoryDialog.StayInTouch
            else -> null
        }
    },
)

/**
 * The dialog that is open over the person page, if any: [dialog]. [dialogs] closes it and runs its save.
 * [error] is a failure to show in it. [today] stamps gift dates.
 */
@Composable
internal fun MemoryDialogs(
    dialog: MemoryDialog?,
    dialogs: DialogSession,
    state: PersonUiState,
    actions: PersonActions,
    today: LocalDate,
    error: String?,
    onOpenEntry: (Long) -> Unit,
    onManageLabels: () -> Unit,
) {
    val name = state.page?.person?.displayName.orEmpty()
    val visibleCategories = state.memory?.categories?.map { it.category }.orEmpty()
    when (val d = dialog) {
        null -> Unit

        is MemoryDialog.AddDetail -> DetailDialog(
            title = stringResource(Res.string.detail_add_to, visibleCategories.firstOrNull { it.id == d.categoryId }?.name.orEmpty()),
            categories = visibleCategories,
            initialCategoryId = d.categoryId,
            initialText = "",
            error = error,
            saving = dialogs.saving,
            onSave = { categoryId, text -> dialogs.save { done -> actions.addDetail(categoryId, text, done) } },
            onDelete = null,
            onDismiss = dialogs::close,
        )

        is MemoryDialog.EditDetail -> DetailDialog(
            title = stringResource(Res.string.detail_edit),
            categories = visibleCategories,
            initialCategoryId = d.detail.categoryId,
            initialText = d.detail.text,
            error = error,
            saving = dialogs.saving,
            onSave = { categoryId, text -> dialogs.save { done -> actions.editDetail(d.detail.id, text, categoryId, done) } },
            onDelete = {
                actions.deleteDetail(d.detail.id)
                dialogs.close()
            },
            onDismiss = dialogs::close,
            onOpenEntry = d.detail.sourceEntryId?.let { entryId ->
                {
                    dialogs.close()
                    onOpenEntry(entryId)
                }
            },
        )

        MemoryDialog.AddNickname -> NicknameDialog(
            personName = name,
            initial = null,
            error = error,
            saving = dialogs.saving,
            onSave = { nickname -> dialogs.save { done -> actions.addNickname(nickname, done) } },
            onRemove = null,
            onDismiss = dialogs::close,
        )

        is MemoryDialog.EditNickname -> NicknameDialog(
            personName = name,
            initial = d.nickname.name,
            error = error,
            saving = dialogs.saving,
            onSave = { nickname -> dialogs.save { done -> actions.changeNickname(d.nickname.handle, nickname, done) } },
            onRemove = {
                actions.removeNickname(d.nickname.handle)
                dialogs.close()
            },
            onDismiss = dialogs::close,
        )

        MemoryDialog.AddDate -> DateDialog(
            initial = null,
            defaultMonth = today.month.ordinal + 1,
            error = error,
            saving = dialogs.saving,
            onSave = { label, month, day, year, yearly, headsUp ->
                dialogs.save { done -> actions.addDate(label, month, day, year, yearly, headsUp, done) }
            },
            onDelete = null,
            onDismiss = dialogs::close,
        )

        is MemoryDialog.EditDate -> DateDialog(
            initial = d.date,
            defaultMonth = d.date.month,
            error = error,
            saving = dialogs.saving,
            onSave = { label, month, day, year, yearly, headsUp ->
                dialogs.save { done -> actions.editDate(d.date.id, label, month, day, year, yearly, headsUp, done) }
            },
            onDelete = {
                actions.deleteDate(d.date.id)
                dialogs.close()
            },
            onDismiss = dialogs::close,
        )

        MemoryDialog.AddGift -> GiftDialog(
            personName = name,
            initial = null,
            today = today,
            givenBefore = actions::givenBefore,
            error = error,
            saving = dialogs.saving,
            onSave = { text, occasion, _, _, _ -> dialogs.save { done -> actions.addGift(text, occasion, done) } },
            onDelete = null,
            onDismiss = dialogs::close,
        )

        is MemoryDialog.EditGift -> GiftDialog(
            personName = name,
            initial = d.gift,
            today = today,
            givenBefore = null,
            error = error,
            saving = dialogs.saving,
            onSave = { text, occasion, status, bought, given ->
                dialogs.save { done -> actions.editGift(d.gift.id, text, occasion, status, bought, given, done) }
            },
            onDelete = {
                actions.deleteGift(d.gift.id)
                dialogs.close()
            },
            onDismiss = dialogs::close,
        )

        MemoryDialog.Labels -> LabelsDialog(
            all = state.allLabels,
            initial = state.relationships?.labels.orEmpty().mapTo(HashSet()) { it.id },
            error = error,
            saving = dialogs.saving,
            onSave = { ids -> dialogs.save { done -> actions.setLabels(ids, done) } },
            onManage = {
                dialogs.close()
                onManageLabels()
            },
            onDismiss = dialogs::close,
        )

        MemoryDialog.AddLink -> {
            val linked = state.relationships?.links.orEmpty().mapTo(HashSet()) { it.otherId }
            LinkDialog(
                personName = name,
                candidates = state.others.filter { it.id !in linked },
                editing = null,
                error = error,
                saving = dialogs.saving,
                onSave = { otherId, otherIs, personIs -> dialogs.save { done -> actions.link(otherId, otherIs, personIs, done) } },
                onDismiss = dialogs::close,
            )
        }

        is MemoryDialog.EditLink -> LinkDialog(
            personName = name,
            candidates = emptyList(),
            editing = d.link,
            error = error,
            saving = dialogs.saving,
            onSave = { _, otherIs, personIs -> dialogs.save { done -> actions.editLink(d.link.linkId, otherIs, personIs, done) } },
            onDismiss = dialogs::close,
        )

        is MemoryDialog.Unlink -> ConfirmDialog(
            title = stringResource(Res.string.unlink_title, d.link.otherName),
            text = stringResource(Res.string.unlink_text, name, d.link.otherName),
            onConfirm = {
                actions.unlink(d.link.linkId)
                dialogs.close()
            },
            onDismiss = dialogs::close,
            confirmText = stringResource(Res.string.unlink),
        )

        MemoryDialog.StayInTouch -> StayInTouchDialog(
            personName = name,
            current = state.stayInTouch,
            error = error,
            saving = dialogs.saving,
            onSave = { weeks -> dialogs.save { done -> actions.setStayInTouch(weeks, done) } },
            onDismiss = dialogs::close,
        )
    }
}
