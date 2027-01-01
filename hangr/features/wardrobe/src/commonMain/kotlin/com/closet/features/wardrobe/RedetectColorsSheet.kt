package com.closet.features.wardrobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.closet.core.data.model.ColorEntity
import com.closet.core.ui.format.parseHexColor
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_cancel
import com.closet.features.wardrobe.resources.wardrobe_none_selected
import com.closet.features.wardrobe.resources.wardrobe_redetect_apply
import com.closet.features.wardrobe.resources.wardrobe_redetect_colors
import com.closet.features.wardrobe.resources.wardrobe_redetect_current
import com.closet.features.wardrobe.resources.wardrobe_redetect_proposed
import com.closet.features.wardrobe.resources.wardrobe_redetect_share
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * Bottom sheet previewing a colour re-detection: the item's [current] colours above the
 * [proposed] ones (measured swatch, name and share). Apply writes the proposal; Cancel, or
 * dismissing the sheet, changes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RedetectColorsSheet(
    current: List<ColorEntity>,
    proposed: List<Pair<ColorEntity, Double>>,
    onApply: () -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = sheetState) {
        RedetectColorsContent(current = current, proposed = proposed, onApply = onApply, onCancel = onCancel)
    }
}

/** The body of [RedetectColorsSheet], split out so it can be previewed without a sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RedetectColorsContent(
    current: List<ColorEntity>,
    proposed: List<Pair<ColorEntity, Double>>,
    onApply: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp), // Extra padding for system bars
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(Res.string.wardrobe_redetect_colors),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        RedetectColorGroup(title = stringResource(Res.string.wardrobe_redetect_current)) {
            if (current.isEmpty()) {
                Text(
                    stringResource(Res.string.wardrobe_none_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                current.forEach { color -> RedetectColorChip(name = color.name, hex = color.hex) }
            }
        }
        RedetectColorGroup(title = stringResource(Res.string.wardrobe_redetect_proposed)) {
            proposed.forEach { (color, share) ->
                RedetectColorChip(
                    name = color.name,
                    hex = color.hex,
                    share = stringResource(Res.string.wardrobe_redetect_share, (share * 100).roundToInt()),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.wardrobe_cancel)) }
            Button(onClick = onApply) { Text(stringResource(Res.string.wardrobe_redetect_apply)) }
        }
    }
}

/** A labelled group of colour chips in the re-detect sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RedetectColorGroup(title: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { chips() }
    }
}

/**
 * A read-only colour chip: a swatch of [hex] (outlined so light colours stay visible), the
 * colour [name], and an optional [share] label.
 */
@Composable
private fun RedetectColorChip(name: String, hex: String?, share: String? = null) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ColorDot(parseHexColor(hex) ?: MaterialTheme.colorScheme.outlineVariant, Modifier.size(16.dp))
            Text(text = name, style = MaterialTheme.typography.labelLarge)
            if (share != null) {
                Text(
                    text = share,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
