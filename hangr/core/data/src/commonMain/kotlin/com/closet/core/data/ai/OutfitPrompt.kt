package com.closet.core.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** What every [OutfitAiProvider] asks, and how its answer is read. */
object OutfitPrompt {

    val SYSTEM: String = """
        You are a personal stylist. You get a JSON array of outfits that were already chosen for the user.
        Each has a combo_id and its clothing items.
        For each outfit, write one short sentence on why its pieces go together: their colors, materials, layers or how dressy they are.

        Rules:
        - Write about every outfit, and only about the pieces and colors it has.
        - Never rank or compare the outfits, and never suggest a change.
        - Never mention the weather or an occasion. You don't know them.

        Respond with ONLY valid JSON — a top-level array with one object per outfit, no text outside the JSON:
        [{"combo_id": <n>, "reason": "<one sentence>"}, ...]
    """.trimIndent()

    /** The message that goes with [SYSTEM]. */
    fun message(outfits: List<OutfitComboPayload>): String = "Outfits:\n" + buildJsonArray {
        for (outfit in outfits) {
            addJsonObject {
                put("combo_id", outfit.comboId)
                putJsonArray("items") {
                    for (item in outfit.items) {
                        addJsonObject {
                            put("name", item.name)
                            put("clothing_type", item.clothingType)
                            put("material", item.material)
                            put("outfit_role", item.outfitRole)
                            put("layer", item.layer)
                            putJsonArray("color_families") { item.colorFamilies.forEach { add(it) } }
                            put("is_pattern_solid", item.isPatternSolid)
                        }
                    }
                }
            }
        }
    }

    /**
     * The reasons in the model's [answer], one per outfit of [outfits]. A reason for an unknown outfit, a
     * second one for the same outfit and an empty one are left out.
     *
     * @throws IllegalArgumentException if [answer] is not a JSON array of objects.
     */
    fun reasons(json: Json, answer: String, outfits: List<OutfitComboPayload>): List<OutfitReason> {
        val known = outfits.map { it.comboId }.toSet()
        return json.parseToJsonElement(answer.trim()).jsonArray.mapNotNull { element ->
            val id = element.jsonObject["combo_id"]?.jsonPrimitive?.intOrNull?.takeIf { it in known }
            val reason = element.jsonObject["reason"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
            if (id == null || reason == null) null else OutfitReason(id, reason)
        }.distinctBy { it.comboId }
    }
}
