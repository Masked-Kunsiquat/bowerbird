package com.closet.features.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.closet.core.data.ai.ChatAction
import com.closet.core.ui.components.ItemPhoto
import com.closet.core.ui.components.ItemRow
import com.closet.core.ui.components.OutfitReasons
import com.closet.core.ui.format.formatDateLong
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_auto_awesome
import com.closet.core.ui.resources.ic_symbol_checkroom
import com.closet.features.chat.model.ChatItemSummary
import com.closet.features.chat.model.ChatMessage
import com.closet.features.chat.resources.Res
import com.closet.features.chat.resources.chat_action_wear_today
import com.closet.features.chat.resources.chat_action_worn_today
import com.closet.features.chat.resources.chat_ai_reason
import com.closet.features.chat.resources.chat_explore_outfits
import com.closet.features.chat.resources.chat_last_worn
import com.closet.features.chat.resources.chat_never_worn
import com.closet.features.chat.resources.chat_other_outfits
import com.closet.features.chat.resources.chat_save_outfit
import com.closet.features.chat.resources.chat_show_all
import com.closet.features.chat.resources.chat_thinking
import com.closet.features.chat.resources.chat_view_piece
import com.closet.features.chat.resources.chat_you_asked
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shared.ui.components.SectionCard
import shared.ui.components.StatusKind
import shared.ui.components.StatusLine
import shared.ui.theme.Spacing

/** What can be tapped in an answer. [saveOutfit] is null where outfits can't be saved. */
internal class AnswerActions(
    val openPiece: (Long) -> Unit,
    val showPieces: (title: String?, ids: List<Long>) -> Unit,
    val wearToday: (Set<Long>, LocalDate?) -> Unit,
    val saveOutfit: ((List<Long>) -> Unit)?,
    val otherOutfits: () -> Unit,
)

/** The chat: what the user asked in bubbles, and each answer straight on the page with its pieces in a card. */
@Composable
internal fun MessageList(
    messages: List<ChatMessage>,
    isIndexReady: Boolean,
    listState: LazyListState,
    worn: Set<Set<Long>>,
    today: LocalDate?,
    actions: AnswerActions,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.item),
        verticalArrangement = Arrangement.spacedBy(Spacing.screen),
    ) {
        if (!isIndexReady) item(key = "index_notice") { IndexNotReady() }
        items(messages) { message ->
            when (message) {
                is ChatMessage.User -> Question(message.text)
                is ChatMessage.Assistant.Text -> AnswerText(message.text)
                is ChatMessage.Assistant.WithItems -> PiecesAnswer(message, actions)
                is ChatMessage.Assistant.WithOutfit -> OutfitAnswer(message, worn, today, actions)
                is ChatMessage.Assistant.Thinking -> StatusLine(StatusKind.Working, stringResource(Res.string.chat_thinking), Modifier.readAloud())
                is ChatMessage.Assistant.Error -> StatusLine(StatusKind.Problem, message.text, Modifier.readAloud())
            }
        }
    }
}

@Composable
private fun Question(text: String) {
    val spoken = stringResource(Res.string.chat_you_asked, text)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { contentDescription = spoken },
        )
    }
}

@Composable
private fun AnswerText(text: String) = Text(text, Modifier.readAloud(), style = MaterialTheme.typography.bodyLarge)

/** A screen reader reads it when it appears: nothing else says that the answer is there. */
private fun Modifier.readAloud() = semantics { liveRegion = LiveRegionMode.Polite }

/** A sentence and the first few pieces it is about. The others are on a page of their own, so the chat stays short. */
@Composable
private fun PiecesAnswer(message: ChatMessage.Assistant.WithItems, actions: AnswerActions) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.screen)) {
        AnswerText(message.text)
        if (message.items.isNotEmpty()) {
            SectionCard(title = null) {
                message.items.take(FIRST_PIECES).forEach { PieceRow(it, actions.openPiece) }
                if (message.items.size > FIRST_PIECES) {
                    CardButton(stringResource(Res.string.chat_show_all, message.items.size)) {
                        actions.showPieces(message.title, message.items.map { it.id })
                    }
                }
            }
        }
        message.action?.let { SuggestedAction(it, message.items, actions) }
    }
}

/** One piece and when it was last worn. */
@Composable
internal fun PieceRow(piece: ChatItemSummary, onOpen: (Long) -> Unit) = ItemRow(
    name = piece.name,
    imagePath = piece.imagePath,
    onClick = { onOpen(piece.id) },
    summary = piece.lastWorn?.let { stringResource(Res.string.chat_last_worn, formatDateLong(it)) } ?: stringResource(Res.string.chat_never_worn),
)

/** What the AI suggests doing next. A piece that is already in the card needs no second way in. */
@Composable
private fun SuggestedAction(action: ChatAction, shown: List<ChatItemSummary>, actions: AnswerActions) {
    when (action) {
        // Only comes with an outfit, whose card has its own button.
        is ChatAction.LogOutfit -> Unit

        is ChatAction.OpenItem -> if (shown.take(FIRST_PIECES).none { it.id == action.itemId }) {
            OutlinedButton(onClick = { actions.openPiece(action.itemId) }) { Text(stringResource(Res.string.chat_view_piece)) }
        }

        is ChatAction.OpenRecommendations ->
            OutlinedButton(onClick = actions.otherOutfits) { Text(stringResource(Res.string.chat_explore_outfits)) }
    }
}

/** An outfit, why it was chosen, and what to do with it. "Wear today" is there only for an outfit meant for today. */
@Composable
private fun OutfitAnswer(message: ChatMessage.Assistant.WithOutfit, worn: Set<Set<Long>>, today: LocalDate?, actions: AnswerActions) {
    val ids = message.items.map { it.id }
    val forToday = ids.isNotEmpty() && message.date != null && message.date == today
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.screen)) {
        AnswerText(message.text)
        SectionCard(title = null) {
            OutfitPieces(message.items, actions.openPiece)
            OutfitReasons(message.reasons)
            if (message.reason.isNotEmpty()) AiReason(message.reason)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                if (forToday) {
                    val isWorn = ids.toSet() in worn
                    Button(onClick = { actions.wearToday(ids.toSet(), message.date) }, enabled = !isWorn, modifier = Modifier.weight(1f)) {
                        ButtonText(stringResource(if (isWorn) Res.string.chat_action_worn_today else Res.string.chat_action_wear_today))
                    }
                }
                actions.saveOutfit?.let { save ->
                    OutlinedButton(onClick = { save(ids) }, modifier = Modifier.weight(1f)) { ButtonText(stringResource(Res.string.chat_save_outfit)) }
                }
            }
            CardButton(stringResource(Res.string.chat_other_outfits), actions.otherOutfits)
        }
    }
}

@Composable
private fun ButtonText(text: String) = Text(text, textAlign = TextAlign.Center)

/** Three in a row (two with large text), and no wider than on an upright phone, so the buttons under them stay near. */
@Composable
private fun OutfitPieces(items: List<ChatItemSummary>, onOpen: (Long) -> Unit) {
    // Measured, because lint refuses `fontScale` in shared code.
    val largeText = with(LocalDensity.current) { 10.sp.toPx() >= 15.dp.toPx() }
    val inARow = if (largeText) 2 else 3
    items.chunked(inARow).forEach { row ->
        Row(Modifier.widthIn(max = 400.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
            row.forEach { piece ->
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onOpen(piece.id) },
                    verticalArrangement = Arrangement.spacedBy(Spacing.tight),
                ) {
                    ItemPhoto(piece.imagePath, Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium))
                    Text(
                        piece.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        // Clear of the rounded corner the tap's ripple is cut to.
                        modifier = Modifier.padding(start = Spacing.tight, end = Spacing.tight, bottom = Spacing.tight),
                    )
                }
            }
            repeat(inARow - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** The AI's own words, marked as such. */
@Composable
private fun AiReason(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        Icon(
            painterResource(CoreRes.drawable.ic_symbol_auto_awesome),
            contentDescription = stringResource(Res.string.chat_ai_reason),
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A text button that starts where the card's text does. */
@Composable
private fun CardButton(text: String, onClick: () -> Unit) = TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text(text) }

private const val FIRST_PIECES = 3
