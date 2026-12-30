package com.closet.debug

import android.content.Context
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.NanoAvailability
import com.closet.core.data.ai.tools.ToolCallingChatProvider
import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.model.AiProvider
import com.closet.core.data.repository.AiPreferencesRepository
import com.closet.core.data.repository.CaptionEnrichmentProvider
import com.closet.core.data.util.BitmapUtils
import com.closet.features.chat.ChatRepository
import com.closet.features.chat.ai.OnDeviceChatProvider
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.koin.core.Koin
import shared.nano.NanoInitResult
import shared.nano.NanoInitializer
import shared.nano.lab.LabRequest
import shared.nano.lab.LabTask

/** Sets this debug app to Nano, the way Settings → AI does, so that no round reaches a cloud provider. */
private suspend fun useNano(koin: Koin) {
    val result = koin.get<NanoInitializer>().initNanoFlow().last()
    check(result is NanoInitResult.Success) { "Nano is not ready: $result" }
    koin.get<AiPreferencesRepository>().run {
        setSelectedProvider(AiProvider.Nano)
        setAiEnabled(true)
        setNanoAvailability(NanoAvailability.READY)
    }
}

/**
 * A failure the app would show is an answer worth keeping. Thrown instead, for the round to try again,
 * only when Nano was busy.
 */
private fun JsonObjectBuilder.putFailure(e: Throwable) {
    if (e.isBusy()) throw e
    put("failed", "${e::class.simpleName}: ${e.message.orEmpty()}")
}

private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

/** The assistant: a case's "text" is asked as a new conversation. */
internal class AssistantTask(private val koin: Koin, private val heard: Heard) : LabTask {
    override val name = "assistant"

    override suspend fun prepare() = useNano(koin)

    override fun requests(round: JsonObject, case: JsonObject) = listOf(
        LabRequest("whole") {
            heard.take()
            val reply = koin.get<ChatRepository>().query(case.text("text"))
            val tools = (koin.get<OnDeviceChatProvider>() as? ToolCallingChatProvider)?.supportsTools() == true
            val names = reply.getOrNull()?.itemIds().orEmpty().let { ids ->
                koin.get<ClothingDao>().getItemDetailsByIds(ids).associate { it.item.id to it.item.name }
            }
            buildJsonObject {
                put("tools", tools)
                reply.onSuccess { answer ->
                    put("kind", answer::class.simpleName)
                    put("text", answer.text())
                    (answer as? ChatResponse.WithOutfit)?.let { put("reason", it.reason) }
                    (answer as? ChatResponse.WithStat)?.let { put("value", it.value) }
                    put("item_count", answer.itemIds().size)
                    putJsonArray("items") {
                        for (id in answer.itemIds().take(MOST_ITEMS)) {
                            addJsonObject {
                                put("id", id)
                                put("name", names[id])
                            }
                        }
                    }
                }.onFailure { putFailure(it) }
                put("heard", heard.take())
            }
        },
    )

    private fun ChatResponse.text() = when (this) {
        is ChatResponse.Text -> text
        is ChatResponse.WithItems -> text
        is ChatResponse.WithOutfit -> text
        is ChatResponse.WithStat -> text
    }

    private fun ChatResponse.itemIds(): List<Long> = when (this) {
        is ChatResponse.Text -> emptyList()
        is ChatResponse.WithItems -> itemIds
        is ChatResponse.WithOutfit -> itemIds
        is ChatResponse.WithStat -> itemIds
    }

    private companion object {
        /** The never-worn answer alone names hundreds. */
        const val MOST_ITEMS = 12
    }
}

/** Photo captions: a case's "item" is the id of a piece. Nothing is saved to the wardrobe. */
internal class CaptionTask(private val koin: Koin) : LabTask {
    override val name = "captions"

    private val captioner get() = koin.get<CaptionEnrichmentProvider>()

    override suspend fun prepare() = withContext(Dispatchers.Main) {
        if (!captioner.isModelDownloaded()) {
            // On a phone that can't have the model, the download never answers.
            withTimeoutOrNull(DOWNLOAD_LIMIT) { captioner.ensureModelDownloaded() }
                ?: error("the caption model was not there after $DOWNLOAD_LIMIT")
        }
    }

    override fun requests(round: JsonObject, case: JsonObject) = listOf(
        LabRequest("whole") {
            val id = case.getValue("item").jsonPrimitive.long
            val item = koin.get<ClothingDao>().getClothingItemEntityById(id) ?: error("no piece $id")
            val photo = File(koin.get<Context>().filesDir, "closet_images/${item.imagePath ?: error("piece $id has no photo")}")
            val bitmap = BitmapUtils.decodeSampledBitmap(photo.path, maxDim = 512) ?: error("the photo of piece $id can't be read")
            val caption = withContext(Dispatchers.Main) { captioner.describe(bitmap) }
            buildJsonObject {
                put("name", item.name)
                put("caption", caption)
            }
        },
    )

    private companion object {
        val DOWNLOAD_LIMIT = 5.minutes
    }
}
