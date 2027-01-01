package com.closet.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherService
import com.closet.features.settings.resources.Res
import com.closet.features.settings.resources.settings_ai_off
import com.closet.features.settings.resources.settings_ai_on
import com.closet.features.settings.resources.settings_backup_summary
import com.closet.features.settings.resources.settings_card_data
import com.closet.features.settings.resources.settings_clear_cache
import com.closet.features.settings.resources.settings_clear_cache_action
import com.closet.features.settings.resources.settings_clear_cache_summary
import com.closet.features.settings.resources.settings_laundry_clean
import com.closet.features.settings.resources.settings_laundry_dirty
import com.closet.features.settings.resources.settings_location_dialog_cancel
import com.closet.features.settings.resources.settings_location_dialog_message
import com.closet.features.settings.resources.settings_location_dialog_open_settings
import com.closet.features.settings.resources.settings_location_dialog_title
import com.closet.features.settings.resources.settings_location_snackbar
import com.closet.features.settings.resources.settings_section_ai_tools
import com.closet.features.settings.resources.settings_section_backup
import com.closet.features.settings.resources.settings_section_wardrobe
import com.closet.features.settings.resources.settings_section_weather
import com.closet.features.settings.resources.settings_temperature_unit
import com.closet.features.settings.resources.settings_title
import com.closet.features.settings.resources.settings_version
import com.closet.features.settings.resources.settings_wardrobe_laundry_day
import com.closet.features.settings.resources.settings_weather_api_key
import com.closet.features.settings.resources.settings_weather_api_key_placeholder
import com.closet.features.settings.resources.settings_weather_enabled
import com.closet.features.settings.resources.settings_weather_enabled_summary
import com.closet.features.settings.resources.settings_weather_service
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.ActionRow
import shared.ui.components.ChoiceRow
import shared.ui.components.SectionCard
import shared.ui.components.SettingRow
import shared.ui.components.SubPageScaffold
import shared.ui.components.SwitchRow
import shared.ui.theme.Spacing

/**
 * Settings screen entry point.
 *
 * Collects all [SettingsViewModel] state and delegates rendering to [SettingsContent].
 *
 * @param onNavigateUp Called when the user taps the back arrow.
 * @param versionName The app's version for the last line; null shows none.
 * @param viewModel Koin-provided [SettingsViewModel]; override in tests.
 */
@Composable
fun SettingsScreen(
    onNavigateUp: () -> Unit,
    onNavigateToBulkWash: () -> Unit = {},
    onNavigateToAiSettings: () -> Unit = {},
    onNavigateToBackup: () -> Unit = {},
    versionName: String? = null,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showRationaleDialog by remember { mutableStateOf(false) }

    val deniedMessage = stringResource(Res.string.settings_location_snackbar)
    val openAppSettings = rememberOpenAppSettings()

    val enableWeather = rememberWeatherEnabler(
        onEnabled = { viewModel.setWeatherEnabled(true) },
        onDeniedCanAskAgain = {
            coroutineScope.launch { snackbarHostState.showSnackbar(deniedMessage) }
        },
        onDeniedPermanently = { showRationaleDialog = true },
    )

    val onWeatherToggle: (Boolean) -> Unit = { enabled ->
        if (!enabled) viewModel.setWeatherEnabled(false) else enableWeather()
    }

    if (showRationaleDialog) {
        PermissionRationaleDialog(
            onOpenSettings = {
                showRationaleDialog = false
                openAppSettings()
            },
            onDismiss = { showRationaleDialog = false },
        )
    }

    SettingsContent(
        state = uiState,
        onWeatherEnabledChange = onWeatherToggle,
        onWeatherServiceChange = viewModel::setWeatherService,
        onGoogleApiKeyChange = viewModel::setGoogleApiKey,
        onTemperatureUnitChange = viewModel::setTemperatureUnit,
        onClearCache = viewModel::clearForecastCache,
        onNavigateToAiSettings = onNavigateToAiSettings,
        onNavigateToBackup = onNavigateToBackup,
        snackbarHostState = snackbarHostState,
        onNavigateUp = onNavigateUp,
        onNavigateToBulkWash = onNavigateToBulkWash,
        versionName = versionName,
    )
}

/**
 * Stateless rendering of the Settings screen: the "Weather", "Wardrobe" and "Data" cards, laid out
 * as Lattice's Settings, then the version. A row that opens a page says what it's set to now.
 */
@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    onWeatherEnabledChange: (Boolean) -> Unit,
    onWeatherServiceChange: (WeatherService) -> Unit,
    onGoogleApiKeyChange: (String) -> Unit,
    onTemperatureUnitChange: (TemperatureUnit) -> Unit,
    onClearCache: () -> Unit,
    onNavigateToAiSettings: () -> Unit,
    onNavigateToBackup: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToBulkWash: () -> Unit = {},
    versionName: String? = null,
) {
    SettingsPage(stringResource(Res.string.settings_title), onNavigateUp, snackbarHostState, modifier) {
        SectionCard(stringResource(Res.string.settings_section_weather)) {
            SwitchRow(
                stringResource(Res.string.settings_weather_enabled),
                state.weatherEnabled,
                onWeatherEnabledChange,
                summary = stringResource(Res.string.settings_weather_enabled_summary),
            )
            if (state.weatherEnabled) {
                Labeled(stringResource(Res.string.settings_weather_service)) {
                    ChoiceRow(WeatherService.entries, state.weatherService, { it.label }, onWeatherServiceChange, tick = false)
                }
                if (state.weatherService == WeatherService.Google) ApiKeyField(state.googleApiKey, onGoogleApiKeyChange)
                Labeled(stringResource(Res.string.settings_temperature_unit)) {
                    ChoiceRow(TemperatureUnit.entries, state.temperatureUnit, { it.label }, onTemperatureUnitChange)
                }
            }
            // Also with the forecast off: it deletes the location the last one was for.
            ActionRow(
                stringResource(Res.string.settings_clear_cache),
                stringResource(Res.string.settings_clear_cache_action),
                onClearCache,
                summary = stringResource(Res.string.settings_clear_cache_summary),
            )
        }
        SectionCard(stringResource(Res.string.settings_section_wardrobe)) {
            SettingRow(
                stringResource(Res.string.settings_wardrobe_laundry_day),
                summary = state.dirtyCount?.let {
                    if (it == 0) stringResource(Res.string.settings_laundry_clean) else pluralStringResource(Res.plurals.settings_laundry_dirty, it, it)
                },
                onClick = onNavigateToBulkWash,
            )
            SettingRow(
                stringResource(Res.string.settings_section_ai_tools),
                summary = if (state.aiEnabled) {
                    stringResource(Res.string.settings_ai_on, stringResource(state.selectedAiProvider.labelRes))
                } else {
                    stringResource(Res.string.settings_ai_off)
                },
                onClick = onNavigateToAiSettings,
            )
        }
        SectionCard(stringResource(Res.string.settings_card_data)) {
            SettingRow(
                stringResource(Res.string.settings_section_backup),
                summary = stringResource(Res.string.settings_backup_summary),
                onClick = onNavigateToBackup,
            )
        }
        versionName?.let {
            Text(
                stringResource(Res.string.settings_version, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The frame of both settings pages: a Back bar over one scrolling column of cards. */
@Composable
internal fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    SubPageScaffold(title, onBack, modifier, snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.screen),
            content = content,
        )
    }
}

/** A setting whose choices sit under its [label]. */
@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

/**
 * Google API key input. Uses [KeyboardType.Password] to suppress autofill
 * suggestions, but text is kept visible so the user can verify the key.
 */
@Composable
private fun ApiKeyField(apiKey: String, onApiKeyChange: (String) -> Unit) {
    val field = rememberFieldText(apiKey)
    OutlinedTextField(
        value = field.text,
        onValueChange = {
            field.onType(it)
            onApiKeyChange(it)
        },
        label = { Text(stringResource(Res.string.settings_weather_api_key)) },
        placeholder = { Text(stringResource(Res.string.settings_weather_api_key_placeholder)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier.fillMaxWidth().then(field.modifier),
    )
}

// ── Dialogs ───────────────────────────────────────────────────────────────────

/**
 * Shown when the user has permanently denied [ACCESS_COARSE_LOCATION].
 * Explains why the permission is needed and offers a direct link to system
 * app settings so the user can grant it without navigating manually.
 */
@Composable
private fun PermissionRationaleDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_location_dialog_title)) },
        text = { Text(stringResource(Res.string.settings_location_dialog_message)) },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(Res.string.settings_location_dialog_open_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.settings_location_dialog_cancel))
            }
        },
    )
}
