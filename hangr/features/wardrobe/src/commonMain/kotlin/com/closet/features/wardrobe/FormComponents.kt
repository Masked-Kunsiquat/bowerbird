package com.closet.features.wardrobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.closet.core.data.model.BrandEntity
import com.closet.core.data.weather.WarmthLevel
import com.closet.core.ui.format.formatDateLong
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_brand_error
import com.closet.features.wardrobe.resources.wardrobe_date_cancel
import com.closet.features.wardrobe.resources.wardrobe_date_clear
import com.closet.features.wardrobe.resources.wardrobe_date_confirm
import com.closet.features.wardrobe.resources.wardrobe_field_brand
import com.closet.features.wardrobe.resources.wardrobe_field_none
import com.closet.features.wardrobe.resources.wardrobe_field_purchase_date
import com.closet.features.wardrobe.resources.wardrobe_override_auto
import com.closet.features.wardrobe.resources.wardrobe_rain_ready_no
import com.closet.features.wardrobe.resources.wardrobe_rain_ready_yes
import com.closet.features.wardrobe.resources.wardrobe_warmth_heavy
import com.closet.features.wardrobe.resources.wardrobe_warmth_light
import com.closet.features.wardrobe.resources.wardrobe_warmth_medium
import com.closet.features.wardrobe.resources.wardrobe_warmth_none
import com.closet.features.wardrobe.resources.wardrobe_warmth_warm
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.SettingRow
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

/** A row of the form: [title] over its [value] ("None" when blank) after [dots] of color, and under it what is wrong. */
@Composable
internal fun FormRow(title: String, value: String, onClick: () -> Unit, dots: List<Color> = emptyList(), error: String? = null) {
    SettingRow(title, onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight), verticalAlignment = Alignment.CenterVertically) {
            for (dot in dots.take(MAX_DOTS)) ColorDot(dot)
            Text(
                value.ifBlank { stringResource(Res.string.wardrobe_field_none) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

/** One line of a [ChoiceSheet]; [next] is the list that follows from it, if any. */
internal class Choice(val label: String, val selected: Boolean, val next: FormList? = null, val onPick: () -> Unit)

/** A list to pick one of: a tap picks and closes, or goes on to the [Choice.next] list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChoiceSheet(title: String, choices: List<Choice>, onNext: (FormList) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.item).semantics { heading() },
        )
        // The next list starts at its top, and a screen reader says its name.
        val scroll = key(title) { rememberScrollState() }
        Column(Modifier.semantics { paneTitle = title }.selectableGroup().verticalScroll(scroll).padding(bottom = Spacing.screen)) {
            for (choice in choices) {
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = choice.selected, role = Role.RadioButton) {
                            choice.onPick()
                            if (choice.next != null) onNext(choice.next) else onDismiss()
                        }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = Spacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.screen),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = choice.selected, onClick = null)
                    Text(choice.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (choice.next != null) Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** [MultiSelectSheet] over ids: Save calls [onToggle] for each one that changed. */
@Composable
internal fun TickSheet(
    title: StringResource,
    items: List<MultiSelectItem<Unit>>,
    selectedIds: Set<Long>,
    onToggle: (Long) -> Unit,
    onClose: () -> Unit,
) {
    MultiSelectSheet(
        title = stringResource(title),
        items = items,
        selectedIds = selectedIds,
        onDismiss = onClose,
        onConfirm = { picked ->
            items.map { it.id }.filter { (it in picked) != (it in selectedIds) }.forEach(onToggle)
            onClose()
        },
    )
}

/** The level in words; null is Auto, with the level it stands for. */
@Composable
internal fun warmthText(level: WarmthLevel?, derived: WarmthLevel): String =
    level?.let { stringResource(it.labelRes) } ?: stringResource(Res.string.wardrobe_override_auto, stringResource(derived.labelRes).lowercase())

/** Yes or no; null is Auto, with the answer it stands for. */
@Composable
internal fun rainReadyText(ready: Boolean?, derived: Boolean): String {
    val text = stringResource(if (ready ?: derived) Res.string.wardrobe_rain_ready_yes else Res.string.wardrobe_rain_ready_no)
    return if (ready == null) stringResource(Res.string.wardrobe_override_auto, text.lowercase()) else text
}

private val WarmthLevel.labelRes: StringResource
    get() = when (this) {
        WarmthLevel.NONE -> Res.string.wardrobe_warmth_none
        WarmthLevel.LIGHT -> Res.string.wardrobe_warmth_light
        WarmthLevel.MEDIUM -> Res.string.wardrobe_warmth_medium
        WarmthLevel.WARM -> Res.string.wardrobe_warmth_warm
        WarmthLevel.HEAVY -> Res.string.wardrobe_warmth_heavy
    }

/** The day it was bought; a tap opens the calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PurchaseDateRow(selectedDate: LocalDate?, onDateChange: (LocalDate?) -> Unit) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    FormRow(stringResource(Res.string.wardrobe_field_purchase_date), selectedDate?.let { formatDateLong(it) }.orEmpty(), onClick = { showDatePicker = true })
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate?.let(::localDateToUtcMillis),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { onDateChange(utcMillisToLocalDate(it)) }
                    showDatePicker = false
                }) {
                    Text(stringResource(Res.string.wardrobe_date_confirm))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDateChange(null)
                        showDatePicker = false
                    }) {
                        Text(stringResource(Res.string.wardrobe_date_clear))
                    }
                    TextButton(onClick = { showDatePicker = false }) {
                        Text(stringResource(Res.string.wardrobe_date_cancel))
                    }
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/** The brand, typed or picked from the list; only one from the list can be saved ([isPicked]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrandAutocompleteField(
    query: String,
    isPicked: Boolean,
    allBrands: List<BrandEntity>,
    onQueryChange: (String) -> Unit,
    onBrandSelect: (BrandEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filteredBrands = allBrands.filter { it.name.contains(query, ignoreCase = true) }
    var expanded by remember { mutableStateOf(false) }
    val showList = expanded && filteredBrands.isNotEmpty()
    // Save stays off until the name is one of the list's, so the field says what is missing.
    val needsPick = query.isNotBlank() && !isPicked && !showList

    ExposedDropdownMenuBox(
        expanded = showList,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                onQueryChange(it)
                expanded = true
            },
            label = { Text(stringResource(Res.string.wardrobe_field_brand)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(showList) },
            singleLine = true,
            isError = needsPick,
            supportingText = if (needsPick) {
                { Text(stringResource(Res.string.wardrobe_brand_error)) }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )

        ExposedDropdownMenu(
            expanded = showList,
            onDismissRequest = { expanded = false },
        ) {
            filteredBrands.forEach { brand ->
                DropdownMenuItem(
                    text = { Text(brand.name) },
                    onClick = {
                        onBrandSelect(brand)
                        expanded = false
                    },
                )
            }
        }
    }
}
