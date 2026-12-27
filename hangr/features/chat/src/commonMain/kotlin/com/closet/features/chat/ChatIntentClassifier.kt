package com.closet.features.chat

import co.touchlab.kermit.Logger
import com.closet.core.data.util.EmbeddingEncoder
import com.closet.features.chat.resources.Res
import kotlin.math.exp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The kinds of question [PatternChatRouter] answers itself, and [NONE] for everything else.
 * The order is the order of the trained weights (`tools/chat-intents/train.py`): append only, and retrain.
 */
enum class ChatIntent { NONE, WEAR_COUNT, NOT_WORN_SINCE, WORN_ON, NEVER_WORN, NEEDS_WASH, LAST_OUTFIT, ITEM_COUNT, MOST_WORN }

/** Tells what kind of question a chat message is. */
interface ChatIntentClassifier {
    /** The kind, [ChatIntent.NONE] when it is none of them or not sure enough, or null when this phone can't tell. */
    suspend fun classify(message: String): ChatIntent?
}

/**
 * A linear classifier on the embedding model that wardrobe search already uses, so it runs on the
 * phone and adds only its [weights]: for each [ChatIntent], one number per embedding dimension and an offset,
 * as little-endian floats. They fit only the embedding model they were trained with ([TRAINED_WITH]).
 */
class EmbeddingChatIntentClassifier(
    private val encoder: EmbeddingEncoder,
    private val weights: suspend () -> ByteArray = { Res.readBytes("files/chat_intents.bin") },
) : ChatIntentClassifier {
    private val mutex = Mutex()
    private var loaded: FloatArray? = null

    override suspend fun classify(message: String): ChatIntent? {
        if (encoder.modelVersion != TRAINED_WITH) return null
        return try {
            val vector = encoder.encode(message).getOrThrow()
            val scores = scores(vector, mutex.withLock { loaded ?: readFloats(weights()).also { loaded = it } })
            val best = scores.indices.maxBy { scores[it] }
            if (scores[best] < SURE) ChatIntent.NONE else ChatIntent.entries[best]
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The exception's own text only: the message is the user's.
            Logger.withTag("ChatRouter").w(e) { "Could not tell the kind of question" }
            null
        }
    }

    companion object {
        internal const val TRAINED_WITH = "arctic-embed-xs-q8-v1"

        /** Below this the question goes on to the assistant: a wrong instant answer is worse than none. */
        internal const val SURE = 0.6f
        private const val ROW = EmbeddingEncoder.HIDDEN_SIZE + 1

        internal fun readFloats(bytes: ByteArray): FloatArray {
            require(bytes.size == ChatIntent.entries.size * ROW * Float.SIZE_BYTES) { "chat_intents.bin has ${bytes.size} bytes" }
            return FloatArray(bytes.size / Float.SIZE_BYTES) { i ->
                Float.fromBits((0..3).fold(0) { bits, b -> bits or ((bytes[i * 4 + b].toInt() and 0xFF) shl (8 * b)) })
            }
        }

        /** The probability of each [ChatIntent] for a question's embedding. */
        internal fun scores(vector: FloatArray, weights: FloatArray): FloatArray {
            require(vector.size == EmbeddingEncoder.HIDDEN_SIZE) { "embedding has ${vector.size} numbers" }
            val raw = FloatArray(ChatIntent.entries.size) { k ->
                var sum = weights[k * ROW + ROW - 1]
                for (i in vector.indices) sum += vector[i] * weights[k * ROW + i]
                sum
            }
            val top = raw.max()
            val exps = FloatArray(raw.size) { exp(raw[it] - top) }
            val total = exps.sum()
            return FloatArray(raw.size) { exps[it] / total }
        }
    }
}
