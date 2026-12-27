package com.closet.platform.gms.recommendations

import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.addJsonObject

/**
 * Structured-output schema for Nano's reasons for outfits. The ML Kit schema compiler (KSP)
 * generates the `GenerableProvider`s. Public because the generated providers expose them publicly
 * (`internal` fails to compile).
 */
@Generable(description = "Why each outfit in the list works")
data class NanoOutfitReasons(
    @Guide(description = "One for each outfit in the list", minItems = 1, maxItems = 3)
    val reasons: List<NanoOutfitReason>,
)

@Generable(description = "Why one outfit works")
data class NanoOutfitReason(
    @Guide(description = "The combo_id of the outfit")
    val comboId: Int,
    @Guide(description = "One short sentence on why its pieces go together")
    val reason: String,
)

/**
 * Serializes the reasons to the JSON array text the plain-text path returns
 * (`[{"combo_id":0,"reason":"…"}, …]`), which `OutfitPrompt.reasons` reads.
 */
internal fun NanoOutfitReasons.toResponseJson(): String = buildJsonArray {
    reasons.forEach { outfit ->
        addJsonObject {
            put("combo_id", outfit.comboId)
            put("reason", outfit.reason)
        }
    }
}.toString()
