package com.closet.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import shared.ui.theme.Spacing

/** A piece in a grid: its square photo (a hanger without one) with [onPhoto] over it, then its name and [details]. */
@Composable
fun PieceTile(
    name: String,
    imagePath: String?,
    modifier: Modifier = Modifier,
    nameLines: Int = 2,
    details: String? = null,
    onPhoto: @Composable BoxScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Box {
            ItemPhoto(imagePath, Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium))
            onPhoto()
        }
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = nameLines,
            overflow = TextOverflow.Ellipsis,
            // In from the edges, or the rounded corners of a tile that can be tapped would cut the letters.
            modifier = Modifier.padding(start = Spacing.tight, top = Spacing.item, end = Spacing.tight, bottom = if (details == null) Spacing.tight else 0.dp),
        )
        if (details != null) {
            Text(
                details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.tight, end = Spacing.tight, bottom = Spacing.tight),
            )
        }
    }
}
