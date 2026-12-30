package com.closet.features.chat

import com.closet.core.data.util.EmbeddingEncoder
import com.closet.core.data.util.UnavailableEmbeddingEncoder
import com.closet.features.chat.resources.Res
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** What the classifier says on real questions was measured in Python (`tools/chat-intents`) and tried on a phone. */
class EmbeddingChatIntentClassifierTest {
    private class FakeEncoder(override val modelVersion: String = EmbeddingChatIntentClassifier.TRAINED_WITH) : EmbeddingEncoder {
        override val isAvailable = true
        override suspend fun encode(text: String) = Result.success(FloatArray(EmbeddingEncoder.HIDDEN_SIZE).also { it[0] = 1f })
    }

    /** Weights that give each kind the score [scores] says for [FakeEncoder]'s vector, half of it from the offset. */
    private fun weights(vararg scores: Pair<ChatIntent, Float>): ByteArray {
        val row = EmbeddingEncoder.HIDDEN_SIZE + 1
        val buffer = ByteBuffer.allocate(ChatIntent.entries.size * row * 4).order(ByteOrder.LITTLE_ENDIAN)
        for ((intent, score) in scores) {
            buffer.putFloat(intent.ordinal * row * 4, score / 2)
            buffer.putFloat((intent.ordinal * row + row - 1) * 4, score / 2)
        }
        return buffer.array()
    }

    @Test fun theHighestScoreWins() = runTest {
        val weights = weights(ChatIntent.WORN_ON to 9f, ChatIntent.MOST_WORN to 5f)
        assertEquals(ChatIntent.WORN_ON, EmbeddingChatIntentClassifier(FakeEncoder(), { weights }).classify("anything"))
    }

    @Test fun notSureEnough_isNone() = runTest {
        val weights = weights(ChatIntent.WORN_ON to 9f, ChatIntent.LAST_OUTFIT to 8.8f)
        assertEquals(ChatIntent.NONE, EmbeddingChatIntentClassifier(FakeEncoder(), { weights }).classify("anything"))
    }

    @Test fun withoutTheModelItWasTrainedWith_itDoesNotKnow() = runTest {
        val weights = weights(ChatIntent.WORN_ON to 9f)
        assertNull(EmbeddingChatIntentClassifier(FakeEncoder("another-model"), { weights }).classify("anything"))
        assertNull(EmbeddingChatIntentClassifier(UnavailableEmbeddingEncoder, { weights }).classify("anything"))
    }

    @Test fun aDamagedWeightsFile_isNoAnswer() = runTest {
        assertNull(EmbeddingChatIntentClassifier(FakeEncoder(), { ByteArray(8) }).classify("anything"))
    }

    @Test fun theBundledWeights_fitAndAreNumbers() = runTest {
        val weights = EmbeddingChatIntentClassifier.readFloats(Res.readBytes("files/chat_intents.bin"))
        assertTrue(weights.all { it.isFinite() } && weights.any { it != 0f })
    }
}
