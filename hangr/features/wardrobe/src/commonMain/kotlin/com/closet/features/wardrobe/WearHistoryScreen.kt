package com.closet.features.wardrobe

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.closet.core.data.dao.ItemWearLog
import com.closet.core.data.repository.LogRepository
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.wardrobe_wear_history
import com.closet.features.wardrobe.resources.wardrobe_wear_history_empty
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.EmptyState
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

/** Every day a piece was worn, newest first; null until they are read. */
class WearHistoryViewModel(savedStateHandle: SavedStateHandle, logRepository: LogRepository) : ViewModel() {
    val history: StateFlow<List<ItemWearLog>?> = logRepository.getLogsForItem(savedStateHandle.toRoute<WearHistoryDestination>().itemId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** The page behind "Show all" in a piece's wear history. */
@Composable
fun WearHistoryScreen(onBack: () -> Unit, onOpenDay: (date: String) -> Unit, viewModel: WearHistoryViewModel = koinViewModel()) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    SubPageScaffold(stringResource(Res.string.wardrobe_wear_history), onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
        ) {
            val logs = history ?: return@LazyColumn
            if (logs.isEmpty()) item { EmptyState(stringResource(Res.string.wardrobe_wear_history_empty)) }
            items(logs, key = { it.id }) { log -> WearRow(log, onClick = { onOpenDay(log.date) }) }
        }
    }
}
