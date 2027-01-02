package com.lattice.features.people.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.lattice.features.people.resources.Res
import com.lattice.features.people.resources.cancel
import com.lattice.features.people.resources.nickname
import com.lattice.features.people.resources.nickname_about
import com.lattice.features.people.resources.nickname_add
import com.lattice.features.people.resources.nickname_edit
import com.lattice.features.people.resources.nickname_remove
import com.lattice.features.people.resources.nickname_remove_text
import com.lattice.features.people.resources.nickname_remove_title
import com.lattice.features.people.resources.save
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.ConfirmDialog
import shared.ui.theme.Spacing

/** Adds a nickname of [personName] (#418), or changes [initial]. [onRemove] is null when adding; when set, Remove asks first. */
@Composable
internal fun NicknameDialog(
    personName: String,
    initial: String?,
    error: String?,
    onSave: (String) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
    saving: Boolean = false,
) {
    var text by rememberSaveable { mutableStateOf(initial.orEmpty()) }
    var confirming by rememberSaveable { mutableStateOf(false) }

    if (confirming && onRemove != null) {
        ConfirmDialog(
            title = stringResource(Res.string.nickname_remove_title, initial.orEmpty()),
            text = stringResource(Res.string.nickname_remove_text, initial.orEmpty(), personName),
            confirmText = stringResource(Res.string.nickname_remove),
            onConfirm = {
                confirming = false
                onRemove()
            },
            onDismiss = { confirming = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) Res.string.nickname_add else Res.string.nickname_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
                OutlinedTextField(
                    readOnly = saving,
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(Res.string.nickname)) },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().testTag("nickname-text"),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text(
                    stringResource(Res.string.nickname_about, personName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = !saving && text.isNotBlank()) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = {
            Row {
                if (onRemove != null) {
                    TextButton(onClick = { confirming = true }, enabled = !saving, modifier = Modifier.testTag("nickname-remove")) {
                        Text(stringResource(Res.string.nickname_remove))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            }
        },
    )
}
