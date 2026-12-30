package com.closet.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.closet.core.data.ai.OutfitReason
import com.closet.core.ui.resources.Res
import com.closet.core.ui.resources.outfit_reason_made_for
import com.closet.core.ui.resources.outfit_reason_not_worn_months
import com.closet.core.ui.resources.outfit_reason_not_worn_weeks
import com.closet.core.ui.resources.outfit_reason_often_together
import com.closet.core.ui.resources.outfit_reason_rain
import com.closet.core.ui.resources.outfit_reason_warm_enough
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Why hangr chose an outfit, a line each; nothing when [reasons] is empty. */
@Composable
fun OutfitReasons(reasons: List<OutfitReason>, modifier: Modifier = Modifier) {
    if (reasons.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        reasons.forEach { reason ->
            Text(
                text = reason.text(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun OutfitReason.text(): String = when (this) {
    is OutfitReason.WarmEnough -> stringResource(Res.string.outfit_reason_warm_enough, "$low ${unit.label}".replace('-', '\u2212'))

    OutfitReason.ForRain -> stringResource(Res.string.outfit_reason_rain)

    OutfitReason.OftenWornTogether -> stringResource(Res.string.outfit_reason_often_together)

    is OutfitReason.NotWornLately -> {
        val weeks = days / 7
        if (weeks <= MAX_WEEKS) {
            pluralStringResource(Res.plurals.outfit_reason_not_worn_weeks, weeks, weeks)
        } else {
            pluralStringResource(Res.plurals.outfit_reason_not_worn_months, days / 30, days / 30)
        }
    }

    is OutfitReason.MadeFor -> stringResource(Res.string.outfit_reason_made_for, occasion)
}

/** From here on, months read better than weeks. */
private const val MAX_WEEKS = 8
