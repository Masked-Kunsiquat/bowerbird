package com.closet.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.closet.core.ui.resources.Res
import com.closet.core.ui.resources.ic_symbol_checkroom
import org.jetbrains.compose.resources.painterResource
import shared.ui.theme.Spacing

/** One clothing item in a list: its photo, its [name] over an optional [summary] and, at the [end], a number. One tap target. */
@Composable
fun ItemRow(
    name: String,
    imagePath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    end: String? = null,
) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item + Spacing.tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemPhoto(imagePath, Modifier.size(48.dp).clip(MaterialTheme.shapes.small))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        end?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
    }
}

/** A clothing item's photo, or a hanger when there is none. Its name stands beside it, so it has no description. */
@Composable
fun ItemPhoto(imagePath: String?, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (imagePath == null) {
            NoPhoto()
        } else {
            SubcomposeAsyncImage(
                model = imagePath,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                error = { Box(contentAlignment = Alignment.Center) { NoPhoto() } },
            )
        }
    }
}

@Composable
private fun NoPhoto() = Icon(
    painterResource(Res.drawable.ic_symbol_checkroom),
    contentDescription = null,
    modifier = Modifier.size(24.dp),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
)
