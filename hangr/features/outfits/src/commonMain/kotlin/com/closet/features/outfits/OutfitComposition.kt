package com.closet.features.outfits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.closet.core.ui.components.PieceTile
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_add
import com.closet.core.ui.resources.ic_symbol_close
import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.outfits_builder_add_items
import com.closet.features.outfits.resources.outfits_builder_remove_item
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.theme.Spacing

/** Two pieces side by side on a phone, more when it is held sideways. */
internal val PieceColumns = GridCells.Adaptive(140.dp)

/** The outfit's pieces in a grid under [header], each with an X to take it out, and a last tile to add more. */
@Composable
internal fun OutfitComposition(
    members: List<OutfitMember>,
    onRemoveMember: (Long) -> Unit,
    onAddItems: () -> Unit,
    resolveImagePath: (String?) -> String?,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    LazyVerticalGrid(
        columns = PieceColumns,
        contentPadding = PaddingValues(Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
        items(members, key = { it.item.item.id }) { member ->
            val piece = member.item.item
            PieceTile(piece.name, resolveImagePath(piece.imagePath)) {
                RemoveButton(piece.name, onClick = { onRemoveMember(piece.id) }, Modifier.align(Alignment.TopEnd))
            }
        }
        item(key = "add") { AddTile(onAddItems) }
    }
}

/** On a solid circle, so that the X can be seen on any photo. */
@Composable
private fun RemoveButton(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(CoreRes.drawable.ic_symbol_close),
                contentDescription = stringResource(Res.string.outfits_builder_remove_item, name),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val color = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                // Half of the line would fall outside the clip: twice the width shows as 1.5 dp.
                drawRoundRect(outline, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(3.dp.toPx(), pathEffect = dashes))
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(CoreRes.drawable.ic_symbol_add), contentDescription = null, tint = color)
        Text(
            stringResource(Res.string.outfits_builder_add_items),
            style = MaterialTheme.typography.labelLarge,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Spacing.item),
        )
    }
}
