package com.closet.features.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.core.data.repository.WearResult
import com.closet.features.chat.model.ChatMessage
import com.closet.features.chat.resources.Res
import com.closet.features.chat.resources.chat_ai_off
import com.closet.features.chat.resources.chat_answers_by
import com.closet.features.chat.resources.chat_ask_back
import com.closet.features.chat.resources.chat_ask_dressed
import com.closet.features.chat.resources.chat_ask_friday
import com.closet.features.chat.resources.chat_ask_goes_with
import com.closet.features.chat.resources.chat_ask_today
import com.closet.features.chat.resources.chat_ask_unworn
import com.closet.features.chat.resources.chat_ask_work
import com.closet.features.chat.resources.chat_clear_dialog_confirm
import com.closet.features.chat.resources.chat_clear_dialog_message
import com.closet.features.chat.resources.chat_clear_dialog_title
import com.closet.features.chat.resources.chat_index_building_notice
import com.closet.features.chat.resources.chat_input_placeholder
import com.closet.features.chat.resources.chat_new_chat
import com.closet.features.chat.resources.chat_send_button_description
import com.closet.features.chat.resources.chat_title
import com.closet.features.chat.resources.chat_welcome
import com.closet.features.chat.resources.chat_worn_confirmation
import com.closet.features.chat.resources.chat_worn_failed
import com.closet.features.chat.resources.chat_worn_undo
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.ConfirmDialog
import shared.ui.components.SectionCard
import shared.ui.components.SettingRow
import shared.ui.components.StatusKind
import shared.ui.components.StatusLine
import shared.ui.icons.AppIcons
import shared.ui.navigation.OnTabTappedAgain
import shared.ui.theme.Spacing

@Composable
fun ChatScreen(
    onNavigateToItem: (Long) -> Unit,
    onNavigateToRecommendations: () -> Unit,
    onNavigateToLog: ((List<Long>) -> Unit)?,
    onShowPieces: (title: String?, ids: List<Long>) -> Unit,
    viewModel: ChatViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val worn by viewModel.wears.worn.collectAsStateWithLifecycle()
    val today by viewModel.wears.days.collectAsStateWithLifecycle(initialValue = remember { viewModel.wears.today() })
    val wornMessage = stringResource(Res.string.chat_worn_confirmation)
    val undo = stringResource(Res.string.chat_worn_undo)
    val failed = stringResource(Res.string.chat_worn_failed)
    LaunchedEffect(viewModel) {
        // One after the other: a second outfit must not take away the first one's Undo.
        viewModel.wears.results.collect { result ->
            when (result) {
                is WearResult.Worn -> {
                    val tapped = snackbarHostState.showSnackbar(wornMessage, undo.takeIf { result.logId != null }, duration = SnackbarDuration.Long)
                    if (tapped == SnackbarResult.ActionPerformed) viewModel.wears.undo(result)
                }

                WearResult.Failed -> snackbarHostState.showSnackbar(failed)
            }
        }
    }
    ChatContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        worn = worn.filterValues { it == today }.keys,
        today = today,
        onWearToday = viewModel.wears::wear,
        onInputChanged = viewModel::onInputChanged,
        onSendMessage = viewModel::sendMessage,
        onSuggestionSelected = { suggestion ->
            viewModel.onInputChanged(suggestion)
            viewModel.sendMessage()
        },
        onClearChat = viewModel::clearChat,
        onNavigateToItem = onNavigateToItem,
        onNavigateToRecommendations = onNavigateToRecommendations,
        onNavigateToLog = onNavigateToLog,
        onShowPieces = onShowPieces,
    )
}

/** The chat without its view model: the title, the questions to start with or the messages, and the field to ask in. */
@Composable
internal fun ChatContent(
    uiState: ChatUiState,
    onInputChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onSuggestionSelected: (String) -> Unit,
    onClearChat: () -> Unit,
    onNavigateToItem: (Long) -> Unit,
    onNavigateToRecommendations: () -> Unit,
    onNavigateToLog: ((List<Long>) -> Unit)?,
    onShowPieces: (title: String?, ids: List<Long>) -> Unit = { _, _ -> },
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    worn: Set<Set<Long>> = emptySet(),
    today: LocalDate? = null,
    onWearToday: (Set<Long>, LocalDate?) -> Unit = { _, _ -> },
) {
    val listState = rememberLazyListState()
    // Back to the newest answer; nothing is cleared.
    OnTabTappedAgain {
        val end = listState.layoutInfo.totalItemsCount - 1
        if (end >= 0) listState.animateScrollToItem(end)
    }
    ScrollToNewest(uiState, listState)

    var confirmClear by rememberSaveable { mutableStateOf(false) }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(Res.string.chat_clear_dialog_title),
            text = stringResource(Res.string.chat_clear_dialog_message),
            confirmText = stringResource(Res.string.chat_clear_dialog_confirm),
            onConfirm = {
                confirmClear = false
                onClearChat()
            },
            onDismiss = { confirmClear = false },
        )
    }

    BoxWithConstraints {
        // Sideways with the keyboard open, the header would leave nothing of the chat.
        val roomForHeader = maxHeight >= 240.dp
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (roomForHeader) ChatHeader(uiState.providerLabel, onNewChat = { confirmClear = true }.takeIf { uiState.messages.isNotEmpty() })
            },
            bottomBar = { ChatInputBar(uiState.inputText, uiState.isLoading, onInputChanged, onSendMessage) },
        ) { padding ->
            if (uiState.messages.isEmpty()) {
                FirstQuestions(uiState, onSuggestionSelected, Modifier.padding(padding))
            } else {
                MessageList(
                    messages = uiState.messages,
                    isIndexReady = uiState.isIndexReady,
                    listState = listState,
                    worn = worn,
                    today = today,
                    actions = AnswerActions(
                        openPiece = onNavigateToItem,
                        showPieces = onShowPieces,
                        wearToday = onWearToday,
                        saveOutfit = onNavigateToLog,
                        otherOutfits = onNavigateToRecommendations,
                    ),
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

/**
 * Brings a new question to the top, and again once its answer is there, so both can be read together.
 * Coming back from a piece changes nothing: the chat stays where it was left.
 */
@Composable
private fun ScrollToNewest(uiState: ChatUiState, listState: LazyListState) {
    val messages = uiState.messages
    val step = messages.size * 2 + if (messages.lastOrNull() is ChatMessage.Assistant.Thinking) 0 else 1
    var seen by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(step) {
        if (messages.isEmpty()) {
            seen = 0
            listState.scrollToItem(0)
        }
        if (messages.isEmpty() || step == seen) return@LaunchedEffect
        seen = step
        val question = messages.indexOfLast { it is ChatMessage.User }
        // The notice that the index isn't ready stands above the messages, and stays in view with the first one.
        listState.animateScrollToItem(if (question <= 0) 0 else question + if (uiState.isIndexReady) 0 else 1)
    }
}

/** The tab's title, who answers, and [onNewChat] once there is a chat to clear. */
@Composable
private fun ChatHeader(providerLabel: String?, onNewChat: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.item, top = Spacing.item, bottom = Spacing.item)) {
        // With large text the button goes under the title.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.chat_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(vertical = Spacing.item).semantics { heading() },
            )
            onNewChat?.let { TextButton(onClick = it) { Text(stringResource(Res.string.chat_new_chat)) } }
        }
        Text(
            providerLabel?.let { stringResource(Res.string.chat_answers_by, it) } ?: stringResource(Res.string.chat_ai_off),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An empty chat: what it knows, and a few questions to tap. */
@Composable
private fun FirstQuestions(uiState: ChatUiState, onAsk: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.screen),
    ) {
        Text(stringResource(Res.string.chat_welcome), style = MaterialTheme.typography.bodyLarge)
        if (!uiState.isIndexReady) IndexNotReady()
        // What goes with a piece is a question for the AI, and only about a piece that is really here.
        val goesWith = uiState.examplePiece?.takeIf { uiState.providerLabel != null }?.let { stringResource(Res.string.chat_ask_goes_with, it) }
        QuestionCard(
            stringResource(Res.string.chat_ask_dressed),
            listOfNotNull(stringResource(Res.string.chat_ask_today), stringResource(Res.string.chat_ask_work), goesWith),
            onAsk,
        )
        if (uiState.answersFromRecords || uiState.providerLabel != null) {
            QuestionCard(
                stringResource(Res.string.chat_ask_back),
                listOf(stringResource(Res.string.chat_ask_unworn), stringResource(Res.string.chat_ask_friday)),
                onAsk,
            )
        }
    }
}

@Composable
private fun QuestionCard(title: String, questions: List<String>, onAsk: (String) -> Unit) = SectionCard(title) {
    questions.forEach { question -> SettingRow(question, onClick = { onAsk(question) }) }
}

@Composable
internal fun IndexNotReady() = StatusLine(StatusKind.Working, stringResource(Res.string.chat_index_building_notice))

@Composable
private fun ChatInputBar(inputText: String, isLoading: Boolean, onInputChanged: (String) -> Unit, onSend: () -> Unit) {
    val canSend = inputText.isNotBlank() && !isLoading
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.item),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
    ) {
        OutlinedTextField(
            value = inputText,
            onValueChange = onInputChanged,
            placeholder = { Text(stringResource(Res.string.chat_input_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            modifier = Modifier.weight(1f),
        )
        FilledIconButton(onClick = onSend, enabled = canSend, modifier = Modifier.size(48.dp)) {
            Icon(AppIcons.Send, contentDescription = stringResource(Res.string.chat_send_button_description))
        }
    }
}
