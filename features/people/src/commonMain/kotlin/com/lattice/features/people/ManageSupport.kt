package com.lattice.features.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lattice.core.data.util.DataResult
import com.lattice.core.ui.text.UiText
import com.lattice.core.ui.text.refusalText
import com.lattice.core.ui.theme.Spacing
import com.lattice.features.people.resources.Res
import com.lattice.features.people.resources.cancel
import com.lattice.features.people.resources.delete
import com.lattice.features.people.resources.name
import com.lattice.features.people.resources.save
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Runs [step]; a failure becomes [message] (a validation error's own words, else [fallback]).
 * [onDone] then answers whether it was saved: unlike [message], which may already hold the same
 * words, it does so for every step.
 */
internal fun ViewModel.performStep(
    message: MutableStateFlow<UiText?>,
    fallback: UiText,
    onDone: (saved: Boolean) -> Unit = {},
    step: suspend () -> DataResult<*>,
) {
    viewModelScope.launch {
        val result = step()
        if (result is DataResult.Error) message.value = result.throwable.refusalText(fallback)
        onDone(result !is DataResult.Error)
    }
}

/**
 * Adds or renames a category or label. [error] is the ViewModel's message, shown in place.
 * [builtInNote] says why a built-in has no Delete; [onDelete] (your own only) shows Delete, tagged
 * [deleteTag], before Cancel. While [saving], the name can't change and Save and Delete wait.
 */
@Composable
internal fun NameDialog(
    title: String,
    initial: String,
    error: String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    builtInNote: String? = null,
    onDelete: (() -> Unit)? = null,
    deleteTag: String? = null,
    saving: Boolean = false,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.name)) },
                    singleLine = true,
                    readOnly = saving,
                    modifier = Modifier.fillMaxWidth().testTag("name-field"),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                builtInNote?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = !saving, modifier = Modifier.testTag("name-save")) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        enabled = !saving,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = if (deleteTag != null) Modifier.testTag(deleteTag) else Modifier,
                    ) { Text(stringResource(Res.string.delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            }
        },
    )
}
