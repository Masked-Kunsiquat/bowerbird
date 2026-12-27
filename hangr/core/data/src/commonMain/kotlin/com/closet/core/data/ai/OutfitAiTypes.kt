package com.closet.core.data.ai

/** One outfit as an AI reads it. Its answer names the outfit by [comboId], the place on the page from 0. */
data class OutfitComboPayload(
    val comboId: Int,
    val items: List<ClothingItemDto>,
)

/** The AI's one sentence on why outfit [comboId] works. */
data class OutfitReason(
    val comboId: Int,
    val reason: String,
)
