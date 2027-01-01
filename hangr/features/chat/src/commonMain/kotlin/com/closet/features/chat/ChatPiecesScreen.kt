package com.closet.features.chat

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.features.chat.model.ChatItemSummary
import com.closet.features.chat.resources.Res
import com.closet.features.chat.resources.chat_pieces_empty
import com.closet.features.chat.resources.chat_pieces_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.EmptyState
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

/** Every piece an answer is about, on a page of its own. */
@Composable
internal fun ChatPiecesScreen(
    title: String?,
    ids: List<Long>,
    onBack: () -> Unit,
    onOpenPiece: (Long) -> Unit,
    viewModel: ChatPiecesViewModel = koinViewModel(),
) {
    val pieces by viewModel.pieces.collectAsStateWithLifecycle()
    // Also on the way back from a piece, which may have been renamed, worn or deleted there.
    LaunchedEffect(ids) { viewModel.load(ids) }
    ChatPiecesList(title ?: stringResource(Res.string.chat_pieces_title), pieces, onBack, onOpenPiece)
}

/** [pieces] is null until they are read. */
@Composable
internal fun ChatPiecesList(title: String, pieces: List<ChatItemSummary>?, onBack: () -> Unit, onOpenPiece: (Long) -> Unit) {
    SubPageScaffold(title, onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
        ) {
            if (pieces == null) return@LazyColumn
            if (pieces.isEmpty()) item { EmptyState(stringResource(Res.string.chat_pieces_empty)) }
            items(pieces, key = { it.id }) { PieceRow(it, onOpenPiece) }
        }
    }
}
