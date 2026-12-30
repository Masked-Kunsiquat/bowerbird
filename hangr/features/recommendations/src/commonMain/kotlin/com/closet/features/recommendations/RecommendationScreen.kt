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
import androidx.compose.foundation.shape.CircleShape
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
import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.engine.key
import com.closet.features.recommendations.model.RelaxationNote
import com.closet.features.recommendations.resources.Res
import com.closet.features.recommendations.resources.recs_error_title
import com.closet.features.recommendations.resources.recs_get_suggestions
import com.closet.features.recommendations.resources.recs_no_results_body
import com.closet.features.recommendations.resources.recs_no_results_title
import com.closet.features.recommendations.resources.recs_page_indicator_description
import com.closet.features.recommendations.resources.recs_retry
import com.closet.features.recommendations.resources.recs_saved_confirmation
import com.closet.features.recommendations.resources.recs_worn_confirmation
import com.closet.features.recommendations.resources.recs_worn_failed
import com.closet.features.recommendations.resources.recs_worn_undo
import com.closet.features.recommendations.ui.OccasionSheet
import com.closet.features.recommendations.ui.OutfitComboCard
import com.closet.features.recommendations.ui.RelaxationNotes
import com.closet.features.recommendations.ui.WeatherSheet
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Root composable for the outfit recommendations flow.
 *
 * Collects [RecommendationUiState] from [RecommendationViewModel] and delegates
 * rendering to state-specific content. Bottom sheets ([OccasionSheet],
 * [WeatherSheet]) are overlaid on top of the underlying content — they do not
 * replace it.
 *
 * ### One-shot events
 * - [wearResult][RecommendationViewModel.wearResult] — "In today's journal", with Undo.
 * - [saveResult][RecommendationViewModel.saveResult] — shows a [SnackbarHost]
 *   confirmation ("Outfit saved") or error.
 *
 * @param onNavigateUp     Back-navigation lambda — passed in, not handled internally.
 * @param viewModel        Injected by Koin; override only in tests.
 */
@Composable
fun RecommendationScreen(
    onNavigateUp: () -> Unit = {},
    viewModel: RecommendationViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val occasions by viewModel.occasions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) { viewModel.onOpened() }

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
    LaunchedEffect(viewModel) {
        viewModel.saveResult.collect { result ->
            val message = when (result) {
                is SaveResult.Saved -> savedMessage
                is SaveResult.Failed -> result.message
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // ── Underlying content (always rendered) ─────────────────────────
            val contentState = when (uiState) {
                // When a sheet is open, show the content that was visible before
                is RecommendationUiState.OccasionSheet -> RecommendationUiState.Idle

                is RecommendationUiState.WeatherSheet -> RecommendationUiState.Idle

                else -> uiState
            }

            when (contentState) {
                RecommendationUiState.Idle -> IdleContent(
                    onGetSuggestions = viewModel::onGetSuggestionsClicked,
                    modifier = Modifier.fillMaxSize(),
                )

                RecommendationUiState.Loading -> LoadingContent(
                    modifier = Modifier.fillMaxSize(),
                )

                is RecommendationUiState.Results -> ResultsContent(
                    combos = contentState.combos,
                    notes = contentState.notes,
                    resolveImage = { path -> viewModel.resolveImage(path) },
                    worn = worn.filterValues { it == today }.keys,
                    onWearToday = viewModel::onWearToday,
                    onSave = viewModel::onSaveForLater,
                    onRegenerate = viewModel::onRegenerate,
                    modifier = Modifier.fillMaxSize(),
                )

                is RecommendationUiState.NoResults -> NoResultsContent(
                    onRegenerate = viewModel::onRegenerate,
                    modifier = Modifier.fillMaxSize(),
                )

                is RecommendationUiState.Error -> ErrorContent(
                    message = contentState.message,
                    onRetry = viewModel::onGetSuggestionsClicked,
                    modifier = Modifier.fillMaxSize(),
                )

                // Sheets are handled below — these cases are unreachable here
                is RecommendationUiState.OccasionSheet,
                is RecommendationUiState.WeatherSheet,
                -> Unit
            }

            // ── Sheets — overlaid, not full-screen replacements ───────────────
            when (val state = uiState) {
                is RecommendationUiState.OccasionSheet -> {
                    OccasionSheet(
                        occasions = occasions,
                        onSelected = viewModel::onOccasionSelected,
                        onSkip = viewModel::onOccasionSkipped,
                        onDismiss = viewModel::onDismiss,
                    )
                }

                is RecommendationUiState.WeatherSheet -> {
                    WeatherSheet(
                        prefill = state.prefill,
                        unit = state.unit,
                        onConfirm = viewModel::onWeatherConfirmed,
                        onSkip = viewModel::onWeatherSkipped,
                        onDismiss = viewModel::onDismiss,
                    )
                }

                else -> Unit
            }
        }
    }
}

// ─── State content composables ─────────────────────────────────────────────────

/**
 * Shown in [RecommendationUiState.Idle]. Centered "Get Suggestions" button.
 */
@Composable
internal fun IdleContent(
    onGetSuggestions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Button(onClick = onGetSuggestions) {
            Text(stringResource(Res.string.recs_get_suggestions))
        }
    }
}

/**
 * Shown in [RecommendationUiState.Loading]. Centered progress indicator.
 */
@Composable
private fun LoadingContent(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(48.dp),
        )
    }
}

/**
 * Shown in [RecommendationUiState.Results]. Horizontal pager carousel with
 * dot indicators below.
 */
@Composable
internal fun ResultsContent(
    combos: List<OutfitCombo>,
    notes: List<RelaxationNote>,
    resolveImage: (String?) -> String?,
    worn: Set<Set<Long>>,
    onWearToday: (OutfitCombo) -> Unit,
    onSave: (OutfitCombo) -> Unit,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { combos.size })

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // ── Relaxation note (what was relaxed and why) ───────────────────────
        RelaxationNotes(
            notes = notes,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            val combo = combos[page]
            OutfitComboCard(
                combo = combo,
                resolveImage = resolveImage,
                isWorn = combo.key() in worn,
                onWearToday = { onWearToday(combo) },
                onSave = { onSave(combo) },
                onRegenerate = onRegenerate,
            )
        }

        // ── Page indicator dots ───────────────────────────────────────────────
        PagerIndicator(
            pageCount = combos.size,
            currentPage = pagerState.currentPage,
            modifier = Modifier
                .wrapContentHeight()
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        )
    }
}

/**
 * Shown in [RecommendationUiState.NoResults]. The engine ran successfully but
 * couldn't form any valid combos — e.g. wardrobe too small, all items dirty/inactive.
 * Offers a Regenerate button in case the user wants to retry with different filters.
 */
@Composable
private fun NoResultsContent(
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(Res.string.recs_no_results_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.recs_no_results_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRegenerate) {
            Text(stringResource(Res.string.recs_retry))
        }
    }
}

/**
 * Shown in [RecommendationUiState.Error]. Centered error message and retry button.
 */
@Composable
internal fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(Res.string.recs_error_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(onClick = onRetry) {
            Text(stringResource(Res.string.recs_retry))
        }
    }
}

/**
 * Row of dot indicators for a [HorizontalPager]. The active dot uses
 * [MaterialTheme.colorScheme.primary]; inactive dots use a muted variant.
 *
 * @param pageCount   Total number of pages.
 * @param currentPage Zero-based index of the currently visible page.
 */
@Composable
private fun PagerIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.recs_page_indicator_description, currentPage + 1, pageCount)
    Row(
        modifier = modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(pageCount) { index ->
            val isActive = index == currentPage
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(if (isActive) 10.dp else 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        },
                    ),
            )
        }
    }
}
