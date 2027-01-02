package com.lattice.features.journal.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lattice.core.data.db.ContactMode
import com.lattice.core.ui.components.PersonFace
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.contact_call
import com.lattice.features.journal.resources.contact_in_person
import com.lattice.features.journal.resources.contact_messages
import com.lattice.features.journal.resources.contact_mode_description
import com.lattice.features.journal.resources.entry_mark_call
import com.lattice.features.journal.resources.entry_mark_in_person
import com.lattice.features.journal.resources.entry_mark_messages
import org.jetbrains.compose.resources.stringResource
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

/**
 * One person and how contact with them was made, on one line (#199): their face, the name with a [note]
 * under it, and an icon button per mode, in the same place on every row. [nameModifier] is for what a tap
 * on the name does. [onMode] gets the button that was tapped, also the chosen one.
 */
@Composable
internal fun ContactModeRow(
    personId: Long,
    name: String,
    note: String?,
    mode: ContactMode?,
    onMode: (ContactMode) -> Unit,
    modifier: Modifier = Modifier,
    nameModifier: Modifier = Modifier,
    enabled: Boolean = true,
    marks: Boolean = false,
    faceSize: Dp = 32.dp,
    nameStyle: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(nameModifier.weight(1f).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonFace(name, personId = personId, size = faceSize)
            Column(Modifier.padding(start = Spacing.item)) {
                Text(name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        ContactMode.entries.forEach { each ->
            val tag = Modifier.testTag("mode-$personId-${each.name}")
            if (marks) {
                OutlinedIconButton(
                    onClick = { onMode(each) },
                    modifier = tag,
                    enabled = enabled,
                    colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) { Icon(each.icon(), contentDescription = each.markLabel(name)) }
                return@forEach
            }
            OutlinedIconToggleButton(
                checked = mode == each,
                onCheckedChange = { onMode(each) },
                modifier = tag,
                enabled = enabled,
                // The chips' colors, so a chosen mode reads as a chosen person does.
                colors = IconButtonDefaults.outlinedIconToggleButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                border = if (mode == each) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) { Icon(each.icon(), contentDescription = stringResource(Res.string.contact_mode_description, name, each.label())) }
        }
    }
}

@Composable
private fun ContactMode.icon() = when (this) {
    ContactMode.IN_PERSON -> AppIcons.InPerson
    ContactMode.CALL -> AppIcons.Call
    ContactMode.MESSAGES -> AppIcons.Messages
}

/** On a saved entry "Zoe: Call" would sound like calling Zoe. */
@Composable
private fun ContactMode.markLabel(name: String) = when (this) {
    ContactMode.IN_PERSON -> stringResource(Res.string.entry_mark_in_person, name)
    ContactMode.CALL -> stringResource(Res.string.entry_mark_call, name)
    ContactMode.MESSAGES -> stringResource(Res.string.entry_mark_messages, name)
}

@Composable
internal fun ContactMode.label() = when (this) {
    ContactMode.IN_PERSON -> stringResource(Res.string.contact_in_person)
    ContactMode.CALL -> stringResource(Res.string.contact_call)
    ContactMode.MESSAGES -> stringResource(Res.string.contact_messages)
}
