package shared.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

/**
 * One row of a settings card ([SectionCard]): [title] over an optional muted [summary] and any
 * [details], and something at the end. With [onClick] the row is one tap target read as a button,
 * and ends in a decorative › unless [trailing] says otherwise (null for none; what acts on the spot is an [ActionRow]). The text takes the room the end leaves, so a long summary wraps instead of pushing it off.
 */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    trailing: (@Composable () -> Unit)? = if (onClick != null) {
        { RowChevron() }
    } else {
        null
    },
    details: @Composable ColumnScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            details()
        }
        trailing?.invoke()
    }
}

/**
 * A [SettingRow] that does something here instead of opening a page: it ends in a button with the
 * verb ([action]), so it can't be taken for a row that only tells.
 */
@Composable
fun ActionRow(
    title: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    SettingRow(title, modifier, summary = summary, trailing = { TextButton(onClick = onAction, enabled = enabled) { Text(action) } })
}

/** A [SettingRow] that is switched on and off: the words and the switch are one item for a screen reader. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, summary: String? = null) {
    SettingRow(
        title,
        modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        summary = summary,
        trailing = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun RowChevron() {
    Icon(
        AppIcons.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("settings-row-chevron"),
    )
}
