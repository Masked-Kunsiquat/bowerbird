package com.closet.features.recommendations.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.closet.core.data.model.OccasionEntity
import com.closet.features.recommendations.SuggestionForm
import com.closet.features.recommendations.isTempSoFar
import com.closet.features.recommendations.resources.Res
import com.closet.features.recommendations.resources.recs_ask_any
import com.closet.features.recommendations.resources.recs_ask_clear
import com.closet.features.recommendations.resources.recs_ask_from_forecast
import com.closet.features.recommendations.resources.recs_ask_high
import com.closet.features.recommendations.resources.recs_ask_low
import com.closet.features.recommendations.resources.recs_ask_needs_temperature
import com.closet.features.recommendations.resources.recs_ask_occasion
import com.closet.features.recommendations.resources.recs_ask_raining
import com.closet.features.recommendations.resources.recs_ask_show
import com.closet.features.recommendations.resources.recs_ask_title
import com.closet.features.recommendations.resources.recs_ask_wash
import com.closet.features.recommendations.resources.recs_ask_weather
import com.closet.features.recommendations.resources.recs_ask_weather_empty
import com.closet.features.recommendations.resources.recs_ask_windy
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.PinnedSaveBar
import shared.ui.components.SectionCard
import shared.ui.components.SubPageScaffold
import shared.ui.components.SwitchRow
import shared.ui.theme.Spacing

/** One page for everything a suggestion depends on. Nothing has to be filled in. */
@Composable
internal fun AskPage(
    form: SuggestionForm,
    occasions: List<OccasionEntity>,
    onChange: ((SuggestionForm) -> SuggestionForm) -> Unit,
    onShow: () -> Unit,
    onBack: () -> Unit,
    snackbar: SnackbarHostState,
) {
    SubPageScaffold(
        title = stringResource(Res.string.recs_ask_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { PinnedSaveBar(stringResource(Res.string.recs_ask_show), enabled = true, onSave = onShow) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.screen),
        ) {
            SectionCard(stringResource(Res.string.recs_ask_occasion)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                    FilterChip(
                        selected = form.occasionId == null,
                        onClick = { onChange { f -> f.copy(occasionId = null) } },
                        label = { Text(stringResource(Res.string.recs_ask_any)) },
                    )
                    occasions.forEach { occasion ->
                        FilterChip(
                            selected = form.occasionId == occasion.id,
                            onClick = { onChange { f -> f.copy(occasionId = occasion.id) } },
                            label = { Text(occasion.name) },
                        )
                    }
                }
            }
            SectionCard(
                stringResource(Res.string.recs_ask_weather),
                trailing = if (form.hasWeather) {
                    { TextButton(onClick = { onChange { f -> f.withoutWeather() } }) { Text(stringResource(Res.string.recs_ask_clear)) } }
                } else {
                    null
                },
            ) {
                Text(
                    stringResource(
                        when {
                            form.isForecast -> Res.string.recs_ask_from_forecast
                            form.hasWeather && form.weather() == null -> Res.string.recs_ask_needs_temperature
                            else -> Res.string.recs_ask_weather_empty
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                    TemperatureField(stringResource(Res.string.recs_ask_low), form.low, form.unit.label, ImeAction.Next, Modifier.weight(1f)) {
                        onChange { f -> f.copy(low = it) }
                    }
                    TemperatureField(stringResource(Res.string.recs_ask_high), form.high, form.unit.label, ImeAction.Done, Modifier.weight(1f)) {
                        onChange { f -> f.copy(high = it) }
                    }
                }
                SwitchRow(stringResource(Res.string.recs_ask_raining), form.isRaining, { onChange { f -> f.copy(isRaining = it) } })
                SwitchRow(stringResource(Res.string.recs_ask_windy), form.isWindy, { onChange { f -> f.copy(isWindy = it) } })
            }
            SwitchRow(
                stringResource(Res.string.recs_ask_wash),
                form.includeWash,
                { onChange { f -> f.copy(includeWash = it) } },
                Modifier.padding(horizontal = Spacing.screen),
            )
        }
    }
}

@Composable
private fun TemperatureField(label: String, value: String, unit: String, action: ImeAction, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (isTempSoFar(it)) onChange(it) },
        label = { Text(label) },
        suffix = { Text(unit) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = action),
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}
