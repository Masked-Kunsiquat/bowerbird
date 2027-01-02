package com.lattice.features.settings.names

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lattice.core.data.repository.NewNamesRepository
import com.lattice.features.settings.Muted
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.ignored_names_about
import com.lattice.features.settings.resources.ignored_names_bring_back
import com.lattice.features.settings.resources.ignored_names_bring_back_description
import com.lattice.features.settings.resources.ignored_names_none
import com.lattice.features.settings.resources.ignored_names_title
import com.lattice.features.settings.resources.old_names_failed
import com.lattice.features.settings.resources.old_names_read_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.base.result.DataResult
import shared.ui.components.EmptyState
import shared.ui.components.SettingRow
import shared.ui.components.ShowMessage
import shared.ui.components.SubPageScaffold
import shared.ui.text.UiText
import shared.ui.text.text
import shared.ui.text.uiText
import shared.ui.theme.Spacing

/** [names] is null until read; [failed]: they couldn't be. */
data class IgnoredNamesUiState(val names: List<String>? = null, val failed: Boolean = false, val message: UiText? = null)

/** The names the owner said are no people (#419), to offer them again. */
class IgnoredNamesViewModel(private val names: NewNamesRepository) : ViewModel() {
    private val message = MutableStateFlow<UiText?>(null)

    val state: StateFlow<IgnoredNamesUiState> = combine(names.ignored(), message) { ignored, said -> IgnoredNamesUiState(ignored, message = said) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(IgnoredNamesUiState(failed = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), IgnoredNamesUiState())

    fun bringBack(name: String) {
        viewModelScope.launch {
            if (names.bringBack(name) is DataResult.Error) message.value = uiText(Res.string.old_names_failed)
        }
    }

    fun messageShown() {
        message.value = null
    }
}

@Composable
fun IgnoredNamesScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: IgnoredNamesViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    ShowMessage(snackbar, state.message?.text(), onShown = viewModel::messageShown)
    SubPageScaffold(
        title = stringResource(Res.string.ignored_names_title),
        onBack = onBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.tight),
        ) {
            val ignored = state.names
            when {
                state.failed -> item { EmptyState(stringResource(Res.string.old_names_read_failed)) }

                ignored == null -> Unit

                ignored.isEmpty() -> item { EmptyState(stringResource(Res.string.ignored_names_none)) }

                else -> {
                    item { Muted(stringResource(Res.string.ignored_names_about)) }
                    items(ignored, key = { it }) { name ->
                        val says = stringResource(Res.string.ignored_names_bring_back_description, name)
                        SettingRow(name, trailing = {
                            TextButton(
                                onClick = { viewModel.bringBack(name) },
                                modifier = Modifier.testTag("bring-back-$name").semantics { contentDescription = says },
                            ) { Text(stringResource(Res.string.ignored_names_bring_back)) }
                        })
                    }
                }
            }
        }
    }
}
