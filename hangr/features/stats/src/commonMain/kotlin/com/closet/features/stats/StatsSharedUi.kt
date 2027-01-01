package com.closet.features.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.closet.features.stats.resources.Res
import com.closet.features.stats.resources.stats_show_all
import com.closet.features.stats.resources.stats_show_fewer
import org.jetbrains.compose.resources.stringResource
import shared.ui.theme.Spacing

/** One clothing item: its photo, its [name] and, at the [end], a number. One tap target. */
@Composable
internal fun ItemRow(name: String, imagePath: String?, onClick: () -> Unit, modifier: Modifier = Modifier, end: String? = null) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item + Spacing.tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(
                model = imagePath,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        end?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
    }
}

/** [label] and [count] over a bar as long as [fraction] of the row. Read as one item, without the bar. */
@Composable
internal fun CountBar(label: String, count: Int, fraction: Float, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.item), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(count.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            end?.invoke()
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).widthIn(
                    min = if (count >
                        0
                    ) {
                        6.dp
                    } else {
                        0.dp
                    },
                ).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * The first [first] of [rows], and a button that shows the others in place. Only for a list the app
 * itself keeps short (categories, colors, occasions); one that grows with the wardrobe gets a page.
 */
@Composable
internal fun <T> FirstRows(rows: List<T>, first: Int, content: @Composable (List<T>) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    content(if (all) rows else rows.take(first))
    if (rows.size > first) {
        CardButton(if (all) stringResource(Res.string.stats_show_fewer) else stringResource(Res.string.stats_show_all, rows.size)) { all = !all }
    }
}

/** A text button that starts where the card's text does. */
@Composable
internal fun CardButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text(text) }
}
