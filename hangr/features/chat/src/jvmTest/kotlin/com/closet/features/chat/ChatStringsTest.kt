package com.closet.features.chat

import com.closet.features.chat.resources.Res
import com.closet.features.chat.resources.chat_answers_by
import com.closet.features.chat.resources.chat_ask_unworn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.getString

class ChatStringsTest {

    @Test
    fun whoAnswersUsesPositionalArgument() = runTest {
        assertEquals("Answers by Gemini", getString(Res.string.chat_answers_by, "Gemini"))
    }

    @Test
    fun theFirstQuestionsHaveAPlainApostrophe() = runTest {
        assertEquals("What haven't I worn lately?", getString(Res.string.chat_ask_unworn))
    }
}
