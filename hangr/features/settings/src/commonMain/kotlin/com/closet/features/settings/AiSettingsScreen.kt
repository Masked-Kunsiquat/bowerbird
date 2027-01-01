package com.closet.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.ai.BatchCaptionProgress
import com.closet.core.data.model.AiProvider
import com.closet.core.data.worker.WorkState
import com.closet.core.data.worker.WorkStatus
import com.closet.features.settings.resources.Res
import com.closet.features.settings.resources.settings_ai_anthropic_key
import com.closet.features.settings.resources.settings_ai_anthropic_model
import com.closet.features.settings.resources.settings_ai_enable
import com.closet.features.settings.resources.settings_ai_enable_summary
import com.closet.features.settings.resources.settings_ai_gemini_key
import com.closet.features.settings.resources.settings_ai_gemini_model
import com.closet.features.settings.resources.settings_ai_models_loading
import com.closet.features.settings.resources.settings_ai_nano_downloading
import com.closet.features.settings.resources.settings_ai_nano_failed
import com.closet.features.settings.resources.settings_ai_nano_not_supported_alternatives
import com.closet.features.settings.resources.settings_ai_nano_not_supported_dialog_message
import com.closet.features.settings.resources.settings_ai_nano_not_supported_dialog_title
import com.closet.features.settings.resources.settings_ai_nano_not_supported_dismiss
import com.closet.features.settings.resources.settings_ai_nano_not_supported_use_anthropic
import com.closet.features.settings.resources.settings_ai_nano_not_supported_use_gemini
import com.closet.features.settings.resources.settings_ai_nano_not_supported_use_openai
import com.closet.features.settings.resources.settings_ai_nano_problem_busy
import com.closet.features.settings.resources.settings_ai_nano_problem_download_failed
import com.closet.features.settings.resources.settings_ai_nano_problem_needs_update
import com.closet.features.settings.resources.settings_ai_nano_problem_not_available
import com.closet.features.settings.resources.settings_ai_nano_problem_quota_exceeded
import com.closet.features.settings.resources.settings_ai_nano_problem_unreachable
import com.closet.features.settings.resources.settings_ai_nano_status_idle
import com.closet.features.settings.resources.settings_ai_nano_status_loading
import com.closet.features.settings.resources.settings_ai_nano_status_not_supported
import com.closet.features.settings.resources.settings_ai_nano_status_ready
import com.closet.features.settings.resources.settings_ai_openai_base_url
import com.closet.features.settings.resources.settings_ai_openai_base_url_https
import com.closet.features.settings.resources.settings_ai_openai_key
import com.closet.features.settings.resources.settings_ai_openai_model
import com.closet.features.settings.resources.settings_ai_provider
import com.closet.features.settings.resources.settings_ai_provider_anthropic
import com.closet.features.settings.resources.settings_ai_provider_gemini
import com.closet.features.settings.resources.settings_ai_provider_nano
import com.closet.features.settings.resources.settings_ai_provider_openai
import com.closet.features.settings.resources.settings_ai_title
import com.closet.features.settings.resources.settings_image_compress
import com.closet.features.settings.resources.settings_image_compress_failed
import com.closet.features.settings.resources.settings_image_compress_progress
import com.closet.features.settings.resources.settings_image_compress_result
import com.closet.features.settings.resources.settings_image_compress_result_with_failures
import com.closet.features.settings.resources.settings_image_compress_run
import com.closet.features.settings.resources.settings_image_compress_running
import com.closet.features.settings.resources.settings_image_compress_summary
import com.closet.features.settings.resources.settings_image_storage
import com.closet.features.settings.resources.settings_image_storage_used
import com.closet.features.settings.resources.settings_image_storage_used_computing
import com.closet.features.settings.resources.settings_image_storage_used_summary
import com.closet.features.settings.resources.settings_wardrobe_all_backgrounds_removed
import com.closet.features.settings.resources.settings_wardrobe_batch_confirm_cancel
import com.closet.features.settings.resources.settings_wardrobe_batch_confirm_message
import com.closet.features.settings.resources.settings_wardrobe_batch_confirm_ok
import com.closet.features.settings.resources.settings_wardrobe_batch_confirm_title
import com.closet.features.settings.resources.settings_wardrobe_batch_failed
import com.closet.features.settings.resources.settings_wardrobe_batch_result
import com.closet.features.settings.resources.settings_wardrobe_batch_result_with_failures
import com.closet.features.settings.resources.settings_wardrobe_caption_result
import com.closet.features.settings.resources.settings_wardrobe_caption_result_with_failures
import com.closet.features.settings.resources.settings_wardrobe_color_redetect
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_confirm_count
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_confirm_ok
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_confirm_title
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_no_photos
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_only_uncurated
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_progress
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_replaces_yours
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_result
import com.closet.features.settings.resources.settings_wardrobe_color_redetect_summary
import com.closet.features.settings.resources.settings_wardrobe_color_redetecting
import com.closet.features.settings.resources.settings_wardrobe_descriptions_up_to_date
import com.closet.features.settings.resources.settings_wardrobe_enrich_confirm_message
import com.closet.features.settings.resources.settings_wardrobe_enrich_confirm_ok
import com.closet.features.settings.resources.settings_wardrobe_enrich_confirm_title
import com.closet.features.settings.resources.settings_wardrobe_enrich_descriptions
import com.closet.features.settings.resources.settings_wardrobe_enrich_descriptions_summary
import com.closet.features.settings.resources.settings_wardrobe_enriching_descriptions
import com.closet.features.settings.resources.settings_wardrobe_enriching_descriptions_progress
import com.closet.features.settings.resources.settings_wardrobe_management
import com.closet.features.settings.resources.settings_wardrobe_preparing
import com.closet.features.settings.resources.settings_wardrobe_remove_backgrounds
import com.closet.features.settings.resources.settings_wardrobe_remove_backgrounds_summary
import com.closet.features.settings.resources.settings_wardrobe_removing_backgrounds
import com.closet.features.settings.resources.settings_wardrobe_removing_backgrounds_progress
import com.closet.features.settings.resources.settings_wardrobe_search_index
import com.closet.features.settings.resources.settings_wardrobe_search_index_current
import com.closet.features.settings.resources.settings_wardrobe_search_index_failed
import com.closet.features.settings.resources.settings_wardrobe_search_index_rebuild
import com.closet.features.settings.resources.settings_wardrobe_search_index_rebuilding
import com.closet.features.settings.resources.settings_wardrobe_search_index_result
import com.closet.features.settings.resources.settings_wardrobe_search_index_summary
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.nano.NanoSetupProblem
import shared.ui.components.ActionRow
import shared.ui.components.ConfirmDialog
import shared.ui.components.SectionCard
import shared.ui.components.SettingRow
import shared.ui.components.SwitchRow
import shared.ui.theme.Spacing

internal val AiProvider.labelRes: StringResource
    get() = when (this) {
        AiProvider.Nano -> Res.string.settings_ai_provider_nano
        AiProvider.OpenAi -> Res.string.settings_ai_provider_openai
        AiProvider.Anthropic -> Res.string.settings_ai_provider_anthropic
        AiProvider.Gemini -> Res.string.settings_ai_provider_gemini
    }

/**
 * Whether this bulk colour re-detect status earns the result snackbar: a finished run the UI hasn't
 * acknowledged yet that had items to process (a run with nothing queued says nothing).
 */
internal fun WorkStatus.showsColorRedetectResult(lastHandledId: String?): Boolean =
    state == WorkState.SUCCEEDED && id != lastHandledId && total > 0

/**
 * Whether this is the end of a run started here: [before] is the run there was then ("" for none),
 * null when none was started. WorkManager keeps a finished run for a day, so without this its
 * result would show again each time the page opens.
 */
internal fun WorkStatus.finishedAfter(before: String?): Boolean =
    before != null && id != before && (state == WorkState.SUCCEEDED || state == WorkState.FAILED)

/**
 * Shows a result with [show] (a snackbar), then marks it handled with [acknowledge]. A [show]
 * cancelled before it returns (the screen left while the snackbar was up) leaves the result
 * unacknowledged, so it shows again on the next visit.
 */
internal suspend fun showThenAcknowledge(show: suspend () -> Unit, acknowledge: () -> Unit) {
    show()
    acknowledge()
}

@Composable
fun AiSettingsScreen(
    onNavigateUp: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    var nanoNotSupportedDismissed by remember { mutableStateOf(false) }
    // The run before the one started here, so an older run's result isn't told again on a later visit.
    var indexRunBefore by rememberSaveable { mutableStateOf<String?>(null) }
    var compressionRunBefore by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) { viewModel.onAiPageShown() }

    LaunchedEffect(uiState.batchSegWorkStatus?.id, uiState.batchSegWorkStatus?.state) {
        val info = uiState.batchSegWorkStatus ?: return@LaunchedEffect
        if (info.state == WorkState.SUCCEEDED && info.id != uiState.lastHandledBatchId) {
            viewModel.onBatchResultHandled(info.id)
            val done = info.done
            val failed = info.failed
            val msg = if (failed > 0) {
                getPluralString(
                    Res.plurals.settings_wardrobe_batch_result_with_failures,
                    done,
                    done,
                    failed,
                )
            } else {
                getPluralString(
                    Res.plurals.settings_wardrobe_batch_result,
                    done,
                    done,
                )
            }
            snackbarHostState.showSnackbar(msg)
        } else if (info.state == WorkState.FAILED && info.id != uiState.lastHandledBatchId) {
            viewModel.onBatchResultHandled(info.id)
            snackbarHostState.showSnackbar(getString(Res.string.settings_wardrobe_batch_failed))
        }
    }

    LaunchedEffect(uiState.colorRedetectWorkStatus?.id, uiState.colorRedetectWorkStatus?.state) {
        val info = uiState.colorRedetectWorkStatus ?: return@LaunchedEffect
        if (info.showsColorRedetectResult(uiState.lastHandledColorRedetectId)) {
            // done = re-detected, skipped = unchanged (ColorRedetectWork.KEY_UNCHANGED), failed.
            val msg = getPluralString(
                Res.plurals.settings_wardrobe_color_redetect_result,
                info.done,
                info.done,
                info.skipped,
                info.failed,
            )
            showThenAcknowledge(
                show = { snackbarHostState.showSnackbar(msg) },
                acknowledge = { viewModel.onColorRedetectResultHandled(info.id) },
            )
        }
    }

    KeepScreenOn(uiState.batchCaptionProgress != null)

    LaunchedEffect(uiState.captionResult) {
        val result = uiState.captionResult ?: return@LaunchedEffect
        if (result.resultId == uiState.lastHandledCaptionId) return@LaunchedEffect
        // Resolve the message before consuming: consumeResult() clears captionResult (this
        // effect's key), which cancels this coroutine.
        val stoppedReason = result.stoppedReason
        val msg = if (stoppedReason != null) {
            stoppedReason
        } else if (result.failed > 0) {
            getPluralString(
                Res.plurals.settings_wardrobe_caption_result_with_failures,
                result.done,
                result.done,
                result.failed,
            )
        } else {
            getPluralString(
                Res.plurals.settings_wardrobe_caption_result,
                result.done,
                result.done,
            )
        }
        viewModel.onCaptionResultHandled(result.resultId)
        // Show from the screen scope so the restart triggered by consumeResult() can't cancel it.
        snackbarScope.launch { snackbarHostState.showSnackbar(msg) }
        viewModel.onCaptionResultConsumed()
    }

    LaunchedEffect(uiState.compressionWorkStatus?.id, uiState.compressionWorkStatus?.state) {
        val info = uiState.compressionWorkStatus ?: return@LaunchedEffect
        // Only the button starts this, so a run still going when the page opens is the user's own.
        if (info.isRunning && compressionRunBefore == null) compressionRunBefore = ""
        if (info.finishedAfter(compressionRunBefore)) {
            compressionRunBefore = null
            if (info.state == WorkState.FAILED) {
                snackbarHostState.showSnackbar(getString(Res.string.settings_image_compress_failed))
                return@LaunchedEffect
            }
            val done = info.done
            val skipped = info.skipped
            val failed = info.failed
            val msg = if (failed > 0) {
                getPluralString(
                    Res.plurals.settings_image_compress_result_with_failures,
                    done,
                    done,
                    skipped,
                    failed,
                )
            } else {
                getPluralString(
                    Res.plurals.settings_image_compress_result,
                    done,
                    done,
                    skipped,
                )
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(uiState.embeddingWorkStatus?.id, uiState.embeddingWorkStatus?.state) {
        val info = uiState.embeddingWorkStatus ?: return@LaunchedEffect
        if (info.finishedAfter(indexRunBefore)) {
            indexRunBefore = null
            snackbarHostState.showSnackbar(
                when {
                    info.state == WorkState.FAILED || info.failed > 0 -> getString(Res.string.settings_wardrobe_search_index_failed)
                    info.done == 0 -> getString(Res.string.settings_wardrobe_search_index_current)
                    else -> getPluralString(Res.plurals.settings_wardrobe_search_index_result, info.done, info.done)
                },
            )
        }
    }

    LaunchedEffect(uiState.nanoStatus) {
        if (uiState.nanoStatus !is NanoStatus.NotSupported) {
            nanoNotSupportedDismissed = false
        }
    }

    if (uiState.selectedAiProvider == AiProvider.Nano &&
        uiState.nanoStatus is NanoStatus.NotSupported &&
        !nanoNotSupportedDismissed
    ) {
        NanoNotSupportedDialog(
            onSwitchToOpenAi = {
                nanoNotSupportedDismissed = true
                viewModel.onAiProviderSelected(AiProvider.OpenAi)
                viewModel.onAiToggled(true)
            },
            onSwitchToAnthropic = {
                nanoNotSupportedDismissed = true
                viewModel.onAiProviderSelected(AiProvider.Anthropic)
                viewModel.onAiToggled(true)
            },
            onSwitchToGemini = {
                nanoNotSupportedDismissed = true
                viewModel.onAiProviderSelected(AiProvider.Gemini)
                viewModel.onAiToggled(true)
            },
            onDismiss = {
                nanoNotSupportedDismissed = true
            },
        )
    }

    AiSettingsContent(
        aiEnabled = uiState.aiEnabled,
        onAiToggled = viewModel::onAiToggled,
        selectedAiProvider = uiState.selectedAiProvider,
        onAiProviderSelected = viewModel::onAiProviderSelected,
        nanoStatus = uiState.nanoStatus,
        openAiKey = uiState.openAiKey,
        openAiBaseUrl = uiState.openAiBaseUrl,
        openAiModel = uiState.openAiModel,
        onOpenAiKeyChanged = viewModel::onOpenAiKeyChanged,
        onOpenAiBaseUrlChanged = viewModel::onOpenAiBaseUrlChanged,
        onOpenAiModelChanged = viewModel::onOpenAiModelChanged,
        anthropicKey = uiState.anthropicKey,
        anthropicModel = uiState.anthropicModel,
        onAnthropicKeyChanged = viewModel::onAnthropicKeyChanged,
        onAnthropicModelChanged = viewModel::onAnthropicModelChanged,
        geminiKey = uiState.geminiKey,
        geminiModel = uiState.geminiModel,
        onGeminiKeyChanged = viewModel::onGeminiKeyChanged,
        onGeminiModelChanged = viewModel::onGeminiModelChanged,
        openAiModels = uiState.openAiModels,
        openAiModelsLoading = uiState.openAiModelsLoading,
        anthropicModels = uiState.anthropicModels,
        anthropicModelsLoading = uiState.anthropicModelsLoading,
        geminiModels = uiState.geminiModels,
        geminiModelsLoading = uiState.geminiModelsLoading,
        storageUsedBytes = uiState.storageUsedBytes,
        compressionWorkStatus = uiState.compressionWorkStatus,
        onCompressImages = {
            compressionRunBefore = uiState.compressionWorkStatus?.id.orEmpty()
            viewModel.onCompressImages()
        },
        embeddingIndexSize = uiState.embeddingIndexSize,
        embeddingWorkStatus = uiState.embeddingWorkStatus,
        onRebuildEmbeddingIndex = {
            indexRunBefore = uiState.embeddingWorkStatus?.id.orEmpty()
            viewModel.onRebuildEmbeddingIndex()
        },
        segmentationSupported = uiState.segmentationSupported,
        segmentationEligibleCount = uiState.segmentationEligibleCount,
        batchSegWorkStatus = uiState.batchSegWorkStatus,
        onStartBatchSegmentation = viewModel::onStartBatchSegmentation,
        colorRedetectSupported = uiState.colorRedetectSupported,
        colorRedetectUncuratedCount = uiState.colorRedetectUncuratedCount,
        colorRedetectAllCount = uiState.colorRedetectAllCount,
        colorRedetectWorkStatus = uiState.colorRedetectWorkStatus,
        onStartColorRedetect = viewModel::onStartColorRedetect,
        captionSupported = uiState.captionSupported,
        captionEligibleCount = uiState.captionEligibleCount,
        batchCaptionProgress = uiState.batchCaptionProgress,
        onStartBatchCaption = viewModel::onStartBatchCaption,
        onNavigateUp = onNavigateUp,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
internal fun AiSettingsContent(
    aiEnabled: Boolean,
    onAiToggled: (Boolean) -> Unit,
    selectedAiProvider: AiProvider,
    onAiProviderSelected: (AiProvider) -> Unit,
    nanoStatus: NanoStatus,
    openAiKey: String,
    openAiBaseUrl: String,
    openAiModel: String,
    onOpenAiKeyChanged: (String) -> Unit,
    onOpenAiBaseUrlChanged: (String) -> Unit,
    onOpenAiModelChanged: (String) -> Unit,
    anthropicKey: String,
    anthropicModel: String,
    onAnthropicKeyChanged: (String) -> Unit,
    onAnthropicModelChanged: (String) -> Unit,
    geminiKey: String,
    geminiModel: String,
    onGeminiKeyChanged: (String) -> Unit,
    onGeminiModelChanged: (String) -> Unit,
    openAiModels: List<String>,
    openAiModelsLoading: Boolean,
    anthropicModels: List<String>,
    anthropicModelsLoading: Boolean,
    geminiModels: List<String>,
    geminiModelsLoading: Boolean,
    storageUsedBytes: Long,
    compressionWorkStatus: WorkStatus?,
    onCompressImages: () -> Unit,
    embeddingIndexSize: Int,
    embeddingWorkStatus: WorkStatus?,
    onRebuildEmbeddingIndex: () -> Unit,
    segmentationSupported: Boolean,
    segmentationEligibleCount: Int,
    batchSegWorkStatus: WorkStatus?,
    onStartBatchSegmentation: () -> Unit,
    colorRedetectSupported: Boolean,
    colorRedetectUncuratedCount: Int,
    colorRedetectAllCount: Int,
    colorRedetectWorkStatus: WorkStatus?,
    onStartColorRedetect: (onlyUncurated: Boolean) -> Unit,
    captionSupported: Boolean,
    captionEligibleCount: Int,
    batchCaptionProgress: BatchCaptionProgress?,
    onStartBatchCaption: () -> Unit,
    onNavigateUp: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    SettingsPage(stringResource(Res.string.settings_ai_title), onNavigateUp, snackbarHostState) {
        SectionCard(null) {
            SwitchRow(
                stringResource(Res.string.settings_ai_enable),
                aiEnabled,
                onAiToggled,
                summary = stringResource(Res.string.settings_ai_enable_summary),
            )
        }

        if (aiEnabled) {
            AiProviderSection(
                selectedProvider = selectedAiProvider,
                onProviderSelected = onAiProviderSelected,
                nanoStatus = nanoStatus,
                openAiKey = openAiKey,
                openAiBaseUrl = openAiBaseUrl,
                openAiModel = openAiModel,
                onOpenAiKeyChanged = onOpenAiKeyChanged,
                onOpenAiBaseUrlChanged = onOpenAiBaseUrlChanged,
                onOpenAiModelChanged = onOpenAiModelChanged,
                anthropicKey = anthropicKey,
                anthropicModel = anthropicModel,
                onAnthropicKeyChanged = onAnthropicKeyChanged,
                onAnthropicModelChanged = onAnthropicModelChanged,
                geminiKey = geminiKey,
                geminiModel = geminiModel,
                onGeminiKeyChanged = onGeminiKeyChanged,
                onGeminiModelChanged = onGeminiModelChanged,
                openAiModels = openAiModels,
                openAiModelsLoading = openAiModelsLoading,
                anthropicModels = anthropicModels,
                anthropicModelsLoading = anthropicModelsLoading,
                geminiModels = geminiModels,
                geminiModelsLoading = geminiModelsLoading,
            )
        }

        // Wardrobe management: the AI-backed items need AI on; colour re-detect needs no AI,
        // so it (and the card) stays reachable with AI off (#128).
        if (aiEnabled || colorRedetectSupported) {
            SectionCard(stringResource(Res.string.settings_wardrobe_management)) {
                if (aiEnabled) EmbeddingIndexItem(embeddingIndexSize, embeddingWorkStatus, onRebuildEmbeddingIndex)
                if (aiEnabled && segmentationSupported) BatchSegmentationItem(segmentationEligibleCount, batchSegWorkStatus, onStartBatchSegmentation)
                if (colorRedetectSupported) {
                    ColorRedetectItem(colorRedetectUncuratedCount, colorRedetectAllCount, colorRedetectWorkStatus, onStartColorRedetect)
                }
                if (aiEnabled && captionSupported) BatchCaptionItem(captionEligibleCount, batchCaptionProgress, onStartBatchCaption)
            }
        }

        SectionCard(stringResource(Res.string.settings_image_storage)) {
            StorageUsedItem(storageUsedBytes)
            CompressImagesItem(compressionWorkStatus, onCompressImages)
        }
    }
}

// ── AI provider ─────────────────────────────────────────────────────────────

@Composable
private fun AiProviderSection(
    selectedProvider: AiProvider,
    onProviderSelected: (AiProvider) -> Unit,
    nanoStatus: NanoStatus,
    openAiKey: String,
    openAiBaseUrl: String,
    openAiModel: String,
    onOpenAiKeyChanged: (String) -> Unit,
    onOpenAiBaseUrlChanged: (String) -> Unit,
    onOpenAiModelChanged: (String) -> Unit,
    anthropicKey: String,
    anthropicModel: String,
    onAnthropicKeyChanged: (String) -> Unit,
    onAnthropicModelChanged: (String) -> Unit,
    geminiKey: String,
    geminiModel: String,
    onGeminiKeyChanged: (String) -> Unit,
    onGeminiModelChanged: (String) -> Unit,
    openAiModels: List<String>,
    openAiModelsLoading: Boolean,
    anthropicModels: List<String>,
    anthropicModelsLoading: Boolean,
    geminiModels: List<String>,
    geminiModelsLoading: Boolean,
) {
    SectionCard(stringResource(Res.string.settings_ai_provider)) {
        AiProvider.entries.forEach { provider ->
            val isNano = provider == AiProvider.Nano
            val isEnabled = !isNano || nanoStatus !is NanoStatus.NotSupported

            // The row and its button are one choice for a finger and a screen reader.
            SettingRow(
                stringResource(provider.labelRes),
                Modifier.selectable(
                    selected = provider == selectedProvider,
                    enabled = isEnabled,
                    role = Role.RadioButton,
                    onClick = { onProviderSelected(provider) },
                ),
                titleColor = if (isEnabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                trailing = { RadioButton(selected = provider == selectedProvider, onClick = null, enabled = isEnabled) },
            ) {
                if (isNano) {
                    Text(
                        text = when (nanoStatus) {
                            is NanoStatus.NotSupported -> stringResource(Res.string.settings_ai_nano_status_not_supported)
                            is NanoStatus.Checking -> stringResource(Res.string.settings_ai_nano_status_loading)
                            is NanoStatus.Downloading -> stringResource(Res.string.settings_ai_nano_downloading, nanoStatus.progressPct)
                            is NanoStatus.Ready -> stringResource(Res.string.settings_ai_nano_status_ready)
                            is NanoStatus.Idle -> stringResource(Res.string.settings_ai_nano_status_idle)
                            is NanoStatus.Failed -> stringResource(Res.string.settings_ai_nano_failed, stringResource(nanoStatus.problem.text()))
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isEnabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (provider == selectedProvider) {
                when (provider) {
                    AiProvider.OpenAi -> {
                        ProviderSettings(
                            apiKey = openAiKey,
                            onApiKeyChanged = onOpenAiKeyChanged,
                            baseUrl = openAiBaseUrl,
                            onBaseUrlChanged = onOpenAiBaseUrlChanged,
                            model = openAiModel,
                            onModelChanged = onOpenAiModelChanged,
                            availableModels = openAiModels,
                            isLoadingModels = openAiModelsLoading,
                            keyLabel = stringResource(Res.string.settings_ai_openai_key),
                            baseUrlLabel = stringResource(Res.string.settings_ai_openai_base_url),
                            modelLabel = stringResource(Res.string.settings_ai_openai_model),
                        )
                    }

                    AiProvider.Anthropic -> {
                        ProviderSettings(
                            apiKey = anthropicKey,
                            onApiKeyChanged = onAnthropicKeyChanged,
                            model = anthropicModel,
                            onModelChanged = onAnthropicModelChanged,
                            availableModels = anthropicModels,
                            isLoadingModels = anthropicModelsLoading,
                            keyLabel = stringResource(Res.string.settings_ai_anthropic_key),
                            modelLabel = stringResource(Res.string.settings_ai_anthropic_model),
                        )
                    }

                    AiProvider.Gemini -> {
                        ProviderSettings(
                            apiKey = geminiKey,
                            onApiKeyChanged = onGeminiKeyChanged,
                            model = geminiModel,
                            onModelChanged = onGeminiModelChanged,
                            availableModels = geminiModels,
                            isLoadingModels = geminiModelsLoading,
                            keyLabel = stringResource(Res.string.settings_ai_gemini_key),
                            modelLabel = stringResource(Res.string.settings_ai_gemini_model),
                        )
                    }

                    AiProvider.Nano -> { /* No settings for Nano */ }
                }
            }
        }
    }
}

@Composable
private fun ProviderSettings(
    apiKey: String,
    onApiKeyChanged: (String) -> Unit,
    model: String,
    onModelChanged: (String) -> Unit,
    availableModels: List<String>,
    isLoadingModels: Boolean,
    keyLabel: String,
    modelLabel: String,
    baseUrl: String? = null,
    onBaseUrlChanged: ((String) -> Unit)? = null,
    baseUrlLabel: String? = null,
) {
    Column(
        modifier = Modifier.padding(bottom = Spacing.item),
        verticalArrangement = Arrangement.spacedBy(Spacing.item),
    ) {
        val keyField = rememberFieldText(apiKey)
        androidx.compose.material3.OutlinedTextField(
            value = keyField.text,
            onValueChange = {
                keyField.onType(it)
                onApiKeyChanged(it)
            },
            label = { Text(keyLabel) },
            modifier = Modifier.fillMaxWidth().then(keyField.modifier),
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        )

        if (baseUrl != null && onBaseUrlChanged != null && baseUrlLabel != null) {
            BaseUrlField(baseUrl, onBaseUrlChanged, baseUrlLabel)
        }

        ModelSelector(
            selectedModel = model,
            onModelSelected = onModelChanged,
            availableModels = availableModels,
            isLoading = isLoadingModels,
            label = modelLabel,
        )
    }
}

/** Where an OpenAI-compatible server is. Android blocks an unencrypted address (#409), so the field says what it takes. */
@Composable
internal fun BaseUrlField(url: String, onChange: (String) -> Unit, label: String) {
    val field = rememberFieldText(url)
    OutlinedTextField(
        value = field.text,
        onValueChange = {
            field.onType(it)
            onChange(it)
        },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().then(field.modifier),
        singleLine = true,
        placeholder = { Text("https://api.openai.com/v1") },
        isError = field.text.trim().startsWith("http://", ignoreCase = true),
        supportingText = { Text(stringResource(Res.string.settings_ai_openai_base_url_https)) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSelector(
    selectedModel: String,
    onModelSelected: (String) -> Unit,
    availableModels: List<String>,
    isLoading: Boolean,
    label: String,
) {
    var expanded by remember { mutableStateOf(false) }
    val field = rememberFieldText(selectedModel)

    androidx.compose.material3.ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        androidx.compose.material3.OutlinedTextField(
            value = if (isLoading) stringResource(Res.string.settings_ai_models_loading) else field.text,
            onValueChange = {
                field.onType(it)
                onModelSelected(it)
            },
            label = { Text(label) },
            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(androidx.compose.material3.ExposedDropdownMenuAnchorType.PrimaryEditable)
                .fillMaxWidth()
                .then(field.modifier),
            readOnly = false, // Allow manual input if discovery fails
        )

        if (availableModels.isNotEmpty()) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                availableModels.forEach { model ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(model) },
                        onClick = {
                            field.onType(model)
                            onModelSelected(model)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

// ── Wardrobe management ──────────────────────────────────────────────────────

private val WorkStatus?.isRunning: Boolean
    get() = this?.state == WorkState.RUNNING || this?.state == WorkState.ENQUEUED

/** A tool at work: [title], [text] and how far it is; until it has counted its items, only that it is getting ready. */
@Composable
private fun ProgressRow(title: String, text: String, done: Int, total: Int) {
    SettingRow(title, summary = if (total > 0) text else stringResource(Res.string.settings_wardrobe_preparing)) {
        LinearProgressIndicator(
            progress = { if (total > 0) done.toFloat() / total else 0f },
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.tight),
        )
    }
}

/** A tool with nothing to do. */
@Composable
private fun DoneRow(title: String, summary: String? = null) {
    SettingRow(title, summary = summary, titleColor = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun EmbeddingIndexItem(
    indexSize: Int,
    workStatus: WorkStatus?,
    onRebuild: () -> Unit,
) {
    val running = workStatus.isRunning
    SettingRow(
        stringResource(Res.string.settings_wardrobe_search_index),
        summary = if (running) {
            stringResource(Res.string.settings_wardrobe_search_index_rebuilding)
        } else {
            pluralStringResource(Res.plurals.settings_wardrobe_search_index_summary, indexSize, indexSize)
        },
        trailing = {
            if (running) {
                CircularProgressIndicator(modifier = Modifier.padding(Spacing.item), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onRebuild) { Text(stringResource(Res.string.settings_wardrobe_search_index_rebuild)) }
            }
        },
    )
}

@Composable
private fun BatchSegmentationItem(
    eligibleCount: Int,
    workStatus: WorkStatus?,
    onStart: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }

    if (asking) {
        ConfirmDialog(
            stringResource(Res.string.settings_wardrobe_batch_confirm_title),
            stringResource(Res.string.settings_wardrobe_batch_confirm_message),
            stringResource(Res.string.settings_wardrobe_batch_confirm_ok),
            onConfirm = {
                asking = false
                onStart()
            },
            onDismiss = { asking = false },
        )
    }

    if (workStatus != null && workStatus.isRunning) {
        ProgressRow(
            stringResource(Res.string.settings_wardrobe_removing_backgrounds),
            stringResource(Res.string.settings_wardrobe_removing_backgrounds_progress, workStatus.done, workStatus.total),
            workStatus.done,
            workStatus.total,
        )
    } else if (eligibleCount > 0) {
        ActionRow(
            stringResource(Res.string.settings_wardrobe_remove_backgrounds),
            stringResource(Res.string.settings_wardrobe_batch_confirm_ok),
            { asking = true },
            summary = pluralStringResource(Res.plurals.settings_wardrobe_remove_backgrounds_summary, eligibleCount, eligibleCount),
        )
    } else {
        DoneRow(stringResource(Res.string.settings_wardrobe_all_backgrounds_removed))
    }
}

/** Bulk colour re-detect (#128). */
@Composable
private fun ColorRedetectItem(
    uncuratedCount: Int,
    allCount: Int,
    workStatus: WorkStatus?,
    onStart: (onlyUncurated: Boolean) -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }

    if (asking) {
        ColorRedetectConfirmDialog(
            uncuratedCount = uncuratedCount,
            allCount = allCount,
            onConfirm = { onlyUncurated ->
                asking = false
                onStart(onlyUncurated)
            },
            onDismiss = { asking = false },
        )
    }

    if (workStatus != null && workStatus.isRunning) {
        // Every item ends as re-detected (done), unchanged (skipped) or failed.
        val processed = workStatus.done + workStatus.skipped + workStatus.failed
        ProgressRow(
            stringResource(Res.string.settings_wardrobe_color_redetecting),
            stringResource(Res.string.settings_wardrobe_color_redetect_progress, processed, workStatus.total),
            processed,
            workStatus.total,
        )
    } else if (allCount > 0) {
        // The dialog's checkbox picks which items.
        ActionRow(
            stringResource(Res.string.settings_wardrobe_color_redetect),
            stringResource(Res.string.settings_wardrobe_color_redetect_confirm_ok),
            { asking = true },
            summary = stringResource(Res.string.settings_wardrobe_color_redetect_summary),
        )
    } else {
        DoneRow(stringResource(Res.string.settings_wardrobe_color_redetect), stringResource(Res.string.settings_wardrobe_color_redetect_no_photos))
    }
}

@Composable
private fun ColorRedetectConfirmDialog(
    uncuratedCount: Int,
    allCount: Int,
    onConfirm: (onlyUncurated: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var onlyUncurated by rememberSaveable { mutableStateOf(true) }
    val count = if (onlyUncurated) uncuratedCount else allCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_wardrobe_color_redetect_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = onlyUncurated,
                            role = Role.Checkbox,
                            onValueChange = { onlyUncurated = it },
                        ),
                ) {
                    Checkbox(checked = onlyUncurated, onCheckedChange = null)
                    Text(
                        stringResource(Res.string.settings_wardrobe_color_redetect_only_uncurated),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Text(
                    pluralStringResource(
                        Res.plurals.settings_wardrobe_color_redetect_confirm_count,
                        count,
                        count,
                    ),
                )
                if (!onlyUncurated) {
                    Text(
                        stringResource(Res.string.settings_wardrobe_color_redetect_replaces_yours),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(onlyUncurated) }, enabled = count > 0) {
                Text(stringResource(Res.string.settings_wardrobe_color_redetect_confirm_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.settings_wardrobe_batch_confirm_cancel))
            }
        },
    )
}

@Composable
private fun BatchCaptionItem(
    eligibleCount: Int,
    progress: BatchCaptionProgress?,
    onStart: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }

    if (asking) {
        ConfirmDialog(
            stringResource(Res.string.settings_wardrobe_enrich_confirm_title),
            stringResource(Res.string.settings_wardrobe_enrich_confirm_message),
            stringResource(Res.string.settings_wardrobe_enrich_confirm_ok),
            onConfirm = {
                asking = false
                onStart()
            },
            onDismiss = { asking = false },
        )
    }

    if (progress != null) {
        ProgressRow(
            stringResource(Res.string.settings_wardrobe_enriching_descriptions),
            stringResource(Res.string.settings_wardrobe_enriching_descriptions_progress, progress.done + progress.failed, progress.total),
            progress.done + progress.failed,
            progress.total,
        )
    } else if (eligibleCount > 0) {
        ActionRow(
            stringResource(Res.string.settings_wardrobe_enrich_descriptions),
            stringResource(Res.string.settings_wardrobe_enrich_confirm_ok),
            { asking = true },
            summary = pluralStringResource(Res.plurals.settings_wardrobe_enrich_descriptions_summary, eligibleCount, eligibleCount),
        )
    } else {
        DoneRow(stringResource(Res.string.settings_wardrobe_descriptions_up_to_date))
    }
}

// ── Image storage ─────────────────────────────────────────────────────────────

@Composable
private fun StorageUsedItem(storageUsedBytes: Long) {
    SettingRow(
        stringResource(Res.string.settings_image_storage_used),
        summary = if (storageUsedBytes < 0) {
            stringResource(Res.string.settings_image_storage_used_computing)
        } else {
            stringResource(Res.string.settings_image_storage_used_summary, formatBytes(storageUsedBytes))
        },
    )
}

@Composable
private fun CompressImagesItem(
    workStatus: WorkStatus?,
    onStart: () -> Unit,
) {
    if (workStatus != null && workStatus.isRunning) {
        val passed = workStatus.done + workStatus.skipped + workStatus.failed
        ProgressRow(
            stringResource(Res.string.settings_image_compress_running),
            stringResource(Res.string.settings_image_compress_progress, passed, workStatus.total),
            passed,
            workStatus.total,
        )
    } else {
        ActionRow(
            stringResource(Res.string.settings_image_compress),
            stringResource(Res.string.settings_image_compress_run),
            onStart,
            summary = stringResource(Res.string.settings_image_compress_summary),
        )
    }
}

// ── Nano Not Supported dialog ──────────────────────────────────────────────────

@Composable
private fun NanoNotSupportedDialog(
    onSwitchToOpenAi: () -> Unit,
    onSwitchToAnthropic: () -> Unit,
    onSwitchToGemini: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_ai_nano_not_supported_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.settings_ai_nano_not_supported_dialog_message))

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    text = stringResource(Res.string.settings_ai_nano_not_supported_alternatives),
                    style = MaterialTheme.typography.labelLarge,
                )

                TextButton(
                    onClick = onSwitchToOpenAi,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Text(stringResource(Res.string.settings_ai_nano_not_supported_use_openai))
                    }
                }
                TextButton(
                    onClick = onSwitchToAnthropic,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Text(stringResource(Res.string.settings_ai_nano_not_supported_use_anthropic))
                    }
                }
                TextButton(
                    onClick = onSwitchToGemini,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Text(stringResource(Res.string.settings_ai_nano_not_supported_use_gemini))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.settings_ai_nano_not_supported_dismiss))
            }
        },
    )
}

/** Completes "Setup failed: ..." for a failed Gemini Nano setup. */
private fun NanoSetupProblem.text() = when (this) {
    NanoSetupProblem.UNREACHABLE -> Res.string.settings_ai_nano_problem_unreachable
    NanoSetupProblem.NOT_AVAILABLE -> Res.string.settings_ai_nano_problem_not_available
    NanoSetupProblem.NEEDS_UPDATE -> Res.string.settings_ai_nano_problem_needs_update
    NanoSetupProblem.BUSY -> Res.string.settings_ai_nano_problem_busy
    NanoSetupProblem.QUOTA_EXCEEDED -> Res.string.settings_ai_nano_problem_quota_exceeded
    NanoSetupProblem.DOWNLOAD_FAILED -> Res.string.settings_ai_nano_problem_download_failed
}
