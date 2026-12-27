package com.closet.debug

import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.ConversationTurn
import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.ai.OutfitSelection
import com.closet.core.data.ai.tools.ToolCallingChatProvider
import com.closet.core.data.ai.tools.ToolSpec
import com.closet.core.data.ai.tools.ToolStep
import com.closet.core.data.ai.tools.ToolTurn
import com.closet.features.chat.ai.OnDeviceChatProvider
import com.closet.features.recommendations.ai.OnDeviceRecommendationProvider
import com.closet.platform.gms.chat.NanoChatProvider
import com.closet.platform.gms.recommendations.NanoProvider
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.core.module.Module
import org.koin.dsl.module
import shared.nano.OnDeviceAiException

/** What passed between hangr and Nano during one request, in order. */
internal class Heard {
    private val rows = mutableListOf<JsonObject>()
    private var busy: Throwable? = null

    /** The outfits hangr last gave Nano to pick from, best first in hangr's own ranking, and the style asked for. */
    @Volatile var choice: Pair<List<OutfitComboPayload>, String>? = null

    @Synchronized fun add(what: String, more: JsonObjectBuilder.() -> Unit) {
        rows += buildJsonObject {
            put("what", what)
            more()
        }
    }

    fun failure(e: Throwable) {
        if (e.isBusy()) busy = e
        add("failure") { put("error", "${e::class.simpleName}: ${e.message.orEmpty()}") }
    }

    /**
     * Everything since the last call. If Nano was busy, throws that instead, so the round asks again:
     * the app may have hidden it behind its own ranking.
     */
    @Synchronized fun takeUnlessBusy(): JsonArray {
        val hidden = busy
        return take().also { if (hidden != null) throw hidden }
    }

    /** Everything since the last call. */
    @Synchronized fun take(): JsonArray = JsonArray(rows.toList()).also {
        rows.clear()
        busy = null
    }
}

internal fun Throwable.isBusy() = (this as? OnDeviceAiException)?.reason == OnDeviceAiException.Reason.BUSY

/** Puts the listening providers in the place of the app's, so everything around them stays the app's own. */
internal fun listeningModule(heard: Heard): Module = module {
    single<OnDeviceChatProvider> { NanoChatProvider(get()).let { ListeningChatProvider(it, it, heard) } }
    single<OnDeviceRecommendationProvider> { ListeningOutfitProvider(NanoProvider(get()), heard) }
}

/** [chat] and [tools] are the two sides of one provider. */
internal class ListeningChatProvider(
    private val chat: OnDeviceChatProvider,
    private val tools: ToolCallingChatProvider,
    private val heard: Heard,
) : OnDeviceChatProvider by chat, ToolCallingChatProvider by tools {

    override suspend fun chat(userMessage: String, context: String, history: List<ConversationTurn>): Result<ChatResponse> {
        heard.add("context") { put("text", context) }
        return chat.chat(userMessage, context, history).onFailure { heard.failure(it) }
    }

    override suspend fun step(system: String, turns: List<ToolTurn>, tools: List<ToolSpec>, allowTools: Boolean): Result<ToolStep> {
        (turns.lastOrNull() as? ToolTurn.ToolResults)?.results?.forEach { result ->
            heard.add("tool result") {
                put("name", result.name)
                put("result", result.result)
            }
        }
        return this.tools.step(system, turns, tools, allowTools)
            .onSuccess { step ->
                when (step) {
                    is ToolStep.Final -> heard.add("reply") { put("text", step.text) }
                    is ToolStep.Calls -> step.calls.forEach { call ->
                        heard.add("tool call") {
                            put("name", call.name)
                            put("args", call.args)
                        }
                    }
                }
            }
            .onFailure { heard.failure(it) }
    }
}

internal class ListeningOutfitProvider(private val real: OnDeviceRecommendationProvider, private val heard: Heard) :
    OnDeviceRecommendationProvider by real {

    override suspend fun selectOutfits(combos: List<OutfitComboPayload>, styleVibe: String): Result<List<OutfitSelection>> {
        heard.choice = combos to styleVibe
        // With their pieces: the picks name only the number, and the app may replace a pick.
        heard.add("asked") {
            put("outfits", buildJsonObject { for (combo in combos) put("${combo.comboId}", combo.items.joinToString { "${it.id}" }) })
        }
        return real.selectOutfits(combos, styleVibe)
            .onSuccess { picks ->
                picks.forEach { pick ->
                    heard.add("pick") {
                        put("outfit", pick.comboId)
                        put("reason", pick.reason)
                    }
                }
            }
            .onFailure { heard.failure(it) }
    }
}
