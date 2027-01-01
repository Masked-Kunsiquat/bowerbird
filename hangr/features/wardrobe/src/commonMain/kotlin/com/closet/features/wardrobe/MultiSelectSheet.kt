package com.closet.features.wardrobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.closet.core.ui.format.parseHexColor
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_save
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Generic multi-select item for the bottom sheet.
 */
data class MultiSelectItem<out T>(
    val id: Long,
    val label: String,
    val original: T,
    val colorHex: String? = null,
    val icon: DrawableResource? = null,
)

/**
 * A reusable Bottom Sheet for multi-selecting attributes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> MultiSelectSheet(
    title: String,
    items: List<MultiSelectItem<T>>,
    selectedIds: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Kept when the phone turns, and when the piece changes underneath: what is ticked is the user's until Save or Back.
    var currentSelection by rememberSaveable(stateSaver = listSaver({ it.toList() }, { it.toSet() })) { mutableStateOf(selectedIds) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp), // Extra padding for system bars
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TextButton(onClick = { onConfirm(currentSelection.toList()) }) {
                    Text(stringResource(Res.string.wardrobe_save))
                }
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
            ) {
                items(items) { item ->
                    MultiSelectRow(
                        label = item.label,
                        colorHex = item.colorHex,
                        icon = item.icon,
                        isSelected = currentSelection.contains(item.id),
                        onToggle = {
                            currentSelection = if (currentSelection.contains(item.id)) {
                                currentSelection - item.id
                            } else {
                                currentSelection + item.id
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun MultiSelectRow(
    label: String,
    colorHex: String?,
    icon: DrawableResource?,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    ListItem(
        // The sheet's own color shows through.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() }),
        headlineContent = { Text(label) },
        leadingContent = {
            if (colorHex != null) {
                ColorDot(parseHexColor(colorHex) ?: MaterialTheme.colorScheme.outlineVariant, Modifier.size(24.dp))
            } else if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = {
            Checkbox(checked = isSelected, onCheckedChange = null)
        },
    )
}
