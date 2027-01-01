package com.closet.features.chat

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.ui.theme.ClosetTheme
import com.closet.features.chat.model.ChatItemSummary
import com.closet.features.chat.model.ChatMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalTestApi::class)
class ChatContentTest {
    private val done = mutableListOf<String>()
    private val today = LocalDate(2031, 6, 15)
    private val pieces = listOf("Tee", "Jeans", "Boots", "Scarf").mapIndexed { i, name -> ChatItemSummary(i + 1L, name, null) }

    private fun ComposeUiTest.show(
        vararg messages: ChatMessage,
        state: ChatUiState = ChatUiState(),
        worn: Set<Set<Long>> = emptySet(),
    ) = setContent {
        ClosetTheme {
            ChatContent(
                uiState = state.copy(messages = messages.toList()),
                onInputChanged = {},
                onSendMessage = {},
                onSuggestionSelected = { done += "ask $it" },
                onClearChat = { done += "clear" },
                onNavigateToItem = { done += "open $it" },
                onNavigateToRecommendations = { done += "others" },
                onNavigateToLog = { done += "save $it" },
                onShowPieces = { title, ids -> done += "$title $ids" },
                worn = worn,
                today = today,
                onWearToday = { ids, day -> done += "wear $ids $day" },
            )
        }
    }

    private fun outfit(date: LocalDate?) = ChatMessage.Assistant.WithOutfit("Here's an outfit.", pieces.take(3), reason = "", date = date)

    @Test fun aLongAnswerShowsThreePiecesAndOpensTheRest() = runComposeUiTest {
        show(ChatMessage.Assistant.WithItems("You have 4 items you've never worn.", pieces, title = "Never worn"))
        onNodeWithText("Scarf").assertDoesNotExist()
        onNodeWithText("Show all 4").performClick()
        assertEquals(listOf("Never worn [1, 2, 3, 4]"), done)
    }

    @Test fun anOutfitForTodayCanBeWornAndSaved() = runComposeUiTest {
        show(outfit(today))
        onNodeWithText("Wear today").performScrollTo().performClick()
        onNodeWithText("Save outfit").performScrollTo().performClick()
        assertEquals(listOf("wear [1, 2, 3] 2031-06-15", "save [1, 2, 3]"), done)
    }

    @Test fun anOutfitForAnotherDayCanOnlyBeSaved() = runComposeUiTest {
        show(outfit(LocalDate(2031, 6, 16)))
        onNodeWithText("Wear today").assertDoesNotExist()
        onNodeWithText("Save outfit").assertExists()
    }

    @Test fun anOutfitIsWornOnce() = runComposeUiTest {
        show(outfit(today), worn = setOf(setOf(1L, 2L, 3L)))
        onNodeWithText("Worn today").performScrollTo().assertIsNotEnabled()
    }

    @Test fun clearingTheChatAsksFirst() = runComposeUiTest {
        show(ChatMessage.User("hello"))
        onNodeWithText("New chat").performClick()
        assertEquals(emptyList(), done)
        onNodeWithText("Clear").performClick()
        assertEquals(listOf("clear"), done)
    }

    @Test fun theFirstQuestionsNameAPieceThatIsThere() = runComposeUiTest {
        show(state = ChatUiState(examplePiece = "Brown boots"))
        onNodeWithText("What goes with my Brown boots?").performScrollTo().performClick()
        assertEquals(listOf("ask What goes with my Brown boots?"), done)
    }

    @Test fun nothingAsksAboutTheRecordsWhenNobodyCanAnswer() = runComposeUiTest {
        show(state = ChatUiState(answersFromRecords = false, providerLabel = null))
        onNodeWithText("What should I wear today?").assertExists()
        onNodeWithText("What haven't I worn lately?").assertDoesNotExist()
    }

    @Test fun withoutAiNothingAsksWhatGoesWithAPiece() = runComposeUiTest {
        show(state = ChatUiState(examplePiece = "Brown boots", providerLabel = null))
        onNodeWithText("What should I wear today?").assertExists()
        onNodeWithText("What goes with my Brown boots?").assertDoesNotExist()
    }
}
