package shared.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import shared.ui.theme.Spacing

/**
 * A number at a glance: [value] over its [caption] ("Yesterday" / "Last with"), one item that reads
 * [description] ("Last with: Yesterday") and does [onClick], if it has one. Tiles in a row share the width; give
 * the row `height(IntrinsicSize.Min)` and each tile `fillMaxHeight()` to keep them one height.
 */
@Composable
fun StatTile(
    value: String,
    caption: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified,
    description: String = "$caption: $value",
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) {
                    role = Role.Button
                    onClick {
                        onClick()
                        true
                    }
                }
            },
    ) {
        Column(
            Modifier.padding(horizontal = Spacing.item, vertical = Spacing.item + Spacing.tight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.tight),
        ) {
            // A value of words ("12 months ago") wraps in a narrow tile; a number shrinks instead of breaking.
            val style = MaterialTheme.typography.titleLarge
            if (value.any { it.isWhitespace() }) {
                Text(value, style = style, color = valueColor, textAlign = TextAlign.Center)
            } else {
                Text(
                    value,
                    style = style,
                    color = valueColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
                )
            }
            Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
