package shared.meaning

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.LongBuffer
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** GTE small with 8-bit numbers (MIT, `shared/meaning/NOTICE.md`), run by ONNX Runtime on the phone's processor. */
class GteSmall(private val context: Context) : TextModelSource {
    override val id = "gte-small-q8"

    override suspend fun open(): TextModel = withContext(Dispatchers.IO) {
        val pieces = WordPieces(context.assets.open("meaning/vocab.txt").bufferedReader().use { it.readLines() })
        val model = context.assets.open("meaning/gte-small-q8.onnx").use { it.readBytes() }
        val environment = OrtEnvironment.getEnvironment()
        val session = OrtSession.SessionOptions().use { options ->
            // Two: reading a whole journal then leaves the phone's other fast cores alone.
            options.setIntraOpNumThreads(2)
            environment.createSession(model, options)
        }
        Opened(environment, session, pieces)
    }

    private class Opened(private val environment: OrtEnvironment, private val session: OrtSession, private val pieces: WordPieces) : TextModel {
        override suspend fun read(text: String): FloatArray = withContext(Dispatchers.Default) {
            val ids = pieces.of(text)
            tensor(ids).use { input ->
                tensor(LongArray(ids.size) { 1 }).use { mask ->
                    tensor(LongArray(ids.size)).use { types ->
                        session.run(mapOf("input_ids" to input, "attention_mask" to mask, "token_type_ids" to types)).use { result ->
                            // One row of numbers per piece: their mean is the text's.
                            val rows = (result[0] as OnnxTensor).floatBuffer
                            val sum = FloatArray(MEANING_SIZE)
                            for (row in ids.indices) for (i in sum.indices) sum[i] += rows.get(row * MEANING_SIZE + i)
                            val length = sqrt(sum.fold(0.0) { total, x -> total + x * x }).toFloat()
                            check(length > 0f && length.isFinite()) { "the model gave no numbers" }
                            for (i in sum.indices) sum[i] /= length
                            sum
                        }
                    }
                }
            }
        }

        private fun tensor(values: LongArray) = OnnxTensor.createTensor(environment, LongBuffer.wrap(values), longArrayOf(1, values.size.toLong()))

        override fun close() = session.close()
    }
}
