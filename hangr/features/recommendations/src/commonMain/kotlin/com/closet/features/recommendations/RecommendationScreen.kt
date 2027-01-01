package com.closet.features.recommendations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.repository.WearResult
import com.closet.features.recommendations.resources.Res
import com.closet.features.recommendations.resources.recs_ask_change
import com.closet.features.recommendations.resources.recs_error_title
import com.closet.features.recommendations.resources.recs_no_results_body
import com.closet.features.recommendations.resources.recs_no_results_title
import com.closet.features.recommendations.resources.recs_retry
import com.closet.features.recommendations.resources.recs_save_failed
import com.closet.features.recommendations.resources.recs_saved_confirmation
import com.closet.features.recommendations.resources.recs_title
import com.closet.features.recommendations.resources.recs_worn_confirmation
import com.closet.features.recommendations.resources.recs_worn_failed
import com.closet.features.recommendations.resources.recs_worn_undo
import com.closet.features.recommendations.ui.AskPage
import com.closet.features.recommendations.ui.SuggestionsPage
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

/** The suggestions: a page that asks, then the outfits. */
@Composable
fun RecommendationScreen(
    onNavigateUp: () -> Unit = {},
    viewModel: RecommendationViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val occasions by viewModel.occasions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val saved by viewModel.saved.collectAsStateWithLifecycle()

    // ── One-shot: "Wear today" result — show snackbar with Undo ──────────────
    val worn by viewModel.wears.worn.collectAsStateWithLifecycle()
    val today by viewModel.wears.days.collectAsStateWithLifecycle(initialValue = remember { viewModel.wears.today() })
    val wornMessage = stringResource(Res.string.recs_worn_confirmation)
    val undoLabel = stringResource(Res.string.recs_worn_undo)
    val wearFailedMessage = stringResource(Res.string.recs_worn_failed)
    LaunchedEffect(viewModel) {
        // One after the other: a second outfit must not take away the first one's Undo.
        viewModel.wears.results.collect { result ->
            when (result) {
                is WearResult.Worn -> {
                    val tapped = snackbarHostState.showSnackbar(
                        wornMessage,
                        undoLabel.takeIf { result.logId != null },
                        duration = SnackbarDuration.Long,
                    )
                    if (tapped == SnackbarResult.ActionPerformed) viewModel.wears.undo(result)
                }

                WearResult.Failed -> snackbarHostState.showSnackbar(wearFailedMessage)
            }
        }
    }

    // ── One-shot: "Save" result — show snackbar ──────────────────────────────
    val savedMessage = stringResource(Res.string.recs_saved_confirmation)
    val saveFailedMessage = stringResource(Res.string.recs_save_failed)
    LaunchedEffect(viewModel) {
        viewModel.saveResult.collect { result ->
            val message = if (result == SaveResult.Saved) savedMessage else saveFailedMessage
            snackbarHostState.showSnackbar(message)
        }
    }

    when (val state = uiState) {
        RecommendationUiState.Asking -> AskPage(
            form = viewModel.form,
            occasions = occasions,
            onChange = viewModel::onFormChange,
            onShow = viewModel::onShowOutfits,
            onBack = onNavigateUp,
            snackbar = snackbarHostState,
        )

        // A new page for new outfits, so that it starts at the first one.
        is RecommendationUiState.Results -> key(state.combos) {
            SuggestionsPage(
                results = state,
                occasionName = occasions.find { it.id == state.occasionId }?.name,
                unit = viewModel.form.unit,
                resolveImage = viewModel::resolveImage,
                worn = worn.filterValues { it == today }.keys,
                saved = saved,
                onChange = viewModel::onChange,
                onWearToday = viewModel::onWearToday,
                onSave = viewModel::onSave,
                onShowOthers = viewModel::onShowOthers,
                onBack = onNavigateUp,
                snackbar = snackbarHostState,
            )
        }

        RecommendationUiState.Loading -> SubPageScaffold(
            title = stringResource(Res.string.recs_title),
            onBack = onNavigateUp,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }

        RecommendationUiState.NoResults -> MessagePage(
            title = stringResource(Res.string.recs_no_results_title),
            body = stringResource(Res.string.recs_no_results_body),
            action = stringResource(Res.string.recs_ask_change),
            onAction = viewModel::onChange,
            onBack = onNavigateUp,
            snackbar = snackbarHostState,
        )

        is RecommendationUiState.Error -> MessagePage(
            title = stringResource(Res.string.recs_error_title),
            body = state.message,
            action = stringResource(Res.string.recs_retry),
            onAction = viewModel::onShowOutfits,
            onBack = onNavigateUp,
            snackbar = snackbarHostState,
        )
    }
}

/** There are no outfits to show: why, and the way on. */
@Composable
private fun MessagePage(title: String, body: String?, action: String, onAction: () -> Unit, onBack: () -> Unit, snackbar: SnackbarHostState) {
    SubPageScaffold(
        title = stringResource(Res.string.recs_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.item),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            body?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Button(onClick = onAction) { Text(action) }
        }
    }
}
