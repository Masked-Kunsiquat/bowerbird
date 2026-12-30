package com.closet.features.recommendations.engine

import com.closet.core.data.dao.ItemLastWorn
import com.closet.core.data.weather.WarmthLevel
import com.closet.features.recommendations.engine.Requirement.COAT
import com.closet.features.recommendations.engine.Requirement.FOOTWEAR
import com.closet.features.recommendations.engine.Requirement.NOT_TOO_WARM
import com.closet.features.recommendations.engine.Requirement.OCCASION
import com.closet.features.recommendations.engine.Requirement.RAIN
import com.closet.features.recommendations.engine.Requirement.WARMTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** Two-stage engine (#147): the mid-layer and warmth-accessory slots, and the kept requirements as hard filters. */
class EngineRequirementsTest {

    private val engine = OutfitRecommendationEngine()

    /** Every complete outfit [assemble] can return at the base beams, for [kept] on [input]'s day. */
    private fun assembleAll(input: EngineInput, kept: Set<Requirement>): List<OutfitCombo> {
        val plan = planDay(input)
        return engine.assemble(
            input, topN = 100, exclude = emptySet(), random = null,
            coreBeam = OutfitRecommendationEngine.CORE_BEAM,
            beamPerCore = OutfitRecommendationEngine.BEAM_PER_CORE,
            plan = plan,
            kept = kept,
            context = StageTwoContext(plan.warmthNeedClo, false, false),
        )
    }

    private fun assertMeetsAll(results: List<OutfitCombo>, input: EngineInput, kept: Set<Requirement>) {
        val plan = planDay(input)
        assertTrue(results.isNotEmpty(), "expected some outfit")
        results.forEach { assertTrue(engine.meetsAll(it.items, plan, kept), "${it.key()} breaks $kept") }
    }

    private fun top(id: Long, sub: String, level: WarmthLevel = WarmthLevel.NONE, occasions: Set<Long> = emptySet()) =
        item(id, "Top", subcategoryName = sub, warmthLevel = level, occasionIds = occasions)

    private fun List<OutfitCombo>.ids() = map { it.key() }

    // =========================================================================
    // Mid-layer
    // =========================================================================

    @Test
    fun `a sweater can layer over a shirt`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "Shirt"),
                top(2, "Sweater", WarmthLevel.MEDIUM),
                item(3, "Bottom", subcategoryName = "Trousers"),
                item(4, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT),
            ),
            weather = weather(tempLow = 5.0, tempHigh = 10.0),
        )
        assertEquals(0.52, planDay(input).warmthNeedClo!!, 1e-9)
        val results = assembleAll(input, setOf(WARMTH))
        assertTrue(results.any { r -> r.items.map { it.id }.containsAll(listOf(1L, 2L)) }, "results: ${results.ids()}")
        assertMeetsAll(results, input, setOf(WARMTH))
    }

    @Test
    fun `no mid-layer over a sweater core or a one-piece`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "Sweater", WarmthLevel.MEDIUM),
                top(2, "Hoodie", WarmthLevel.LIGHT),
                item(3, "Bottom", subcategoryName = "Trousers"),
                item(4, "OnePiece", subcategoryName = "Dress"),
                item(5, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT),
            ),
            weather = weather(tempLow = 5.0, tempHigh = 10.0),
        )
        val results = assembleAll(input, emptySet())
        assertTrue(results.isNotEmpty())
        results.forEach { r ->
            val tops = r.items.count { it.outfitRole == "Top" }
            assertTrue(tops <= 1, "a mid-layer over a non-base top: ${r.key()}")
            if (r.items.any { it.outfitRole == "OnePiece" }) assertEquals(0, tops, "a top with a one-piece: ${r.key()}")
        }
    }

    // =========================================================================
    // Hard requirements
    // =========================================================================

    @Test
    fun `kept warmth never returns an outfit below the need`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                top(2, "Shirt"),
                top(3, "Sweater", WarmthLevel.MEDIUM),
                top(4, "Cardigan", WarmthLevel.LIGHT),
                item(5, "Bottom", subcategoryName = "Jeans"),
                item(6, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT),
                item(7, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.WARM),
                item(8, "Footwear", subcategoryName = "Boots"),
                item(9, "Accessory", subcategoryName = "Scarf", warmthLevel = WarmthLevel.LIGHT),
            ),
            weather = weather(tempLow = 0.0, tempHigh = 4.0),
        )
        val need = planDay(input).warmthNeedClo!!
        val results = assembleAll(input, setOf(WARMTH))
        assertTrue(results.isNotEmpty())
        results.forEach { assertTrue(Warmth.outfitClo(it.items) >= need - 1e-9, "${it.key()} is below $need") }
        assertMeetsAll(results, input, setOf(WARMTH))
    }

    @Test
    fun `kept footwear always includes shoes`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                top(2, "Polo"),
                item(3, "Bottom"),
                item(4, "Footwear", subcategoryName = "Sneakers"),
                item(5, "Footwear", subcategoryName = "Loafers"),
                item(6, "Accessory", subcategoryName = "Watch"),
            ),
        )
        val results = assembleAll(input, setOf(FOOTWEAR))
        assertTrue(results.isNotEmpty())
        results.forEach { r -> assertTrue(r.items.any { it.outfitRole == "Footwear" }, "no shoes: ${r.key()}") }
        assertMeetsAll(results, input, setOf(FOOTWEAR))
    }

    @Test
    fun `kept rain always includes rain gear`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                top(2, "Shirt"),
                item(3, "Bottom"),
                item(4, "Outerwear", subcategoryName = "Raincoat", warmthLevel = WarmthLevel.LIGHT, rainReady = true),
                item(5, "Outerwear", subcategoryName = "Blazer", warmthLevel = WarmthLevel.LIGHT),
                item(6, "Footwear", subcategoryName = "Sneakers"),
                item(7, "Accessory", subcategoryName = "Watch"),
            ),
            weather = weather(tempLow = 12.0, tempHigh = 15.0, isRaining = true),
        )
        val results = assembleAll(input, setOf(RAIN))
        assertTrue(results.isNotEmpty())
        results.forEach { r -> assertTrue(r.items.any { it.id == 4L }, "no rain gear: ${r.key()}") }
        assertMeetsAll(results, input, setOf(RAIN))
    }

    @Test
    fun `not too warm drops a coat on a hot day`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                top(2, "Sweater", WarmthLevel.MEDIUM),
                item(3, "Bottom", subcategoryName = "Shorts"),
                item(4, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY),
                item(5, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT),
                item(6, "Footwear", subcategoryName = "Sandals"),
            ),
            weather = weather(tempLow = 26.0, tempHigh = 31.0),
        )
        val need = planDay(input).warmthNeedClo!!
        val results = assembleAll(input, setOf(NOT_TOO_WARM))
        assertTrue(results.isNotEmpty())
        results.forEach { r ->
            assertTrue(r.items.none { it.warmthLevel == WarmthLevel.HEAVY }, "a heavy item: ${r.key()}")
            assertTrue(
                Warmth.outfitClo(r.items) <= need + Warmth.NOT_TOO_WARM_MARGIN_CLO + 1e-9,
                "too warm: ${r.key()}",
            )
        }
        assertMeetsAll(results, input, setOf(NOT_TOO_WARM))
    }

    @Test
    fun `favoured sweaters that overshoot with the coat do not crowd out the only feasible outfit`() {
        // 0 C: need 0.72 and cap 1.17. Each sweater (0.45) is short without the coat and over the
        // cap with it (1.50), so only shirt + jeans + coat + boots (1.05) fits the window. The
        // sweaters were last worn 40 days ago (x 1.05), so they outrank "no mid-layer".
        val input = engineInput(
            candidates = listOf(
                top(1, "Shirt"),
                item(2, "Bottom", subcategoryName = "Jeans"),
                item(7, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY),
                item(8, "Footwear", subcategoryName = "Boots"),
            ) + (3L..6L).map { top(it, "Sweater", WarmthLevel.MEDIUM) },
            weather = weather(tempLow = 0.0, tempHigh = 4.0),
            lastWornDates = (3L..6L).associateWith { ItemLastWorn(it, "2026-02-19") },
            today = LocalDate(2026, 3, 31),
        )
        val kept = setOf(WARMTH, NOT_TOO_WARM, FOOTWEAR)
        val results = assembleAll(input, kept)
        assertEquals(listOf(setOf(1L, 2L, 7L, 8L)), results.ids())
        assertMeetsAll(results, input, kept)
    }

    @Test
    fun `warmth and not too warm kept together`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                top(2, "Shirt"),
                top(3, "Sweater", WarmthLevel.MEDIUM),
                top(4, "Hoodie", WarmthLevel.WARM),
                item(5, "Bottom", subcategoryName = "Jeans"),
                item(6, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT),
                item(7, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY),
                item(8, "Footwear", subcategoryName = "Boots", warmthLevel = WarmthLevel.LIGHT),
                item(9, "Accessory", subcategoryName = "Scarf", warmthLevel = WarmthLevel.LIGHT),
            ),
            weather = weather(tempLow = 5.0, tempHigh = 9.0),
        )
        val need = planDay(input).warmthNeedClo!!
        val kept = setOf(WARMTH, NOT_TOO_WARM)
        val results = assembleAll(input, kept)
        assertTrue(results.isNotEmpty())
        results.forEach { r ->
            val clo = Warmth.outfitClo(r.items)
            assertTrue(clo >= need - 1e-9 && clo <= need + Warmth.NOT_TOO_WARM_MARGIN_CLO + 1e-9, "${r.key()} at $clo")
        }
        assertMeetsAll(results, input, kept)
    }

    @Test
    fun `rain gear can come from the footwear after a plain jacket`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                item(2, "Bottom"),
                item(3, "Outerwear", subcategoryName = "Blazer", warmthLevel = WarmthLevel.LIGHT),
                item(4, "Footwear", subcategoryName = "Rain Boots", rainReady = true),
                item(5, "Footwear", subcategoryName = "Sneakers"),
            ),
            weather = weather(tempLow = 12.0, tempHigh = 15.0, isRaining = true),
        )
        val results = assembleAll(input, setOf(RAIN))
        assertTrue(results.isNotEmpty())
        results.forEach { r -> assertTrue(r.items.any { it.id == 4L }, "no rain boots: ${r.key()}") }
        assertTrue(results.any { r -> r.items.any { it.id == 3L } }, "the jacket partial survives: ${results.ids()}")
        assertMeetsAll(results, input, setOf(RAIN))
    }

    // =========================================================================
    // Warmth accessory and occasion
    // =========================================================================

    @Test
    fun `on a warm day a cap can be the general accessory`() {
        val wardrobe = listOf(
            top(1, "T-Shirt"),
            item(2, "Bottom"),
            item(4, "Accessory", subcategoryName = "Hat/Cap", warmthLevel = WarmthLevel.LIGHT),
            item(5, "Accessory", subcategoryName = "Watch"),
        )
        val input = engineInput(candidates = wardrobe, weather = weather(tempLow = 22.0, tempHigh = 25.0))
        assertEquals(0.0, planDay(input).warmthNeedClo!!, 1e-9)
        val warm = assembleAll(input, emptySet())
        assertTrue(warm.any { r -> r.items.any { it.id == 4L } }, "no cap on a warm day: ${warm.ids()}")
        warm.forEach { r -> assertTrue(r.items.count { it.outfitRole == "Accessory" } <= 1, "two accessories: ${r.key()}") }
    }

    @Test
    fun `under not too warm the general accessory counts its insulation`() {
        // Need 0, cap 0.45: the light cap (0.25) fits, the warm one (0.75) does not.
        val input = engineInput(
            candidates = listOf(
                top(1, "T-Shirt"),
                item(2, "Bottom"),
                item(3, "Accessory", subcategoryName = "Hat/Cap", warmthLevel = WarmthLevel.LIGHT),
                item(4, "Accessory", subcategoryName = "Scarf", warmthLevel = WarmthLevel.WARM),
            ),
            weather = weather(tempLow = 22.0, tempHigh = 25.0),
        )
        val results = assembleAll(input, setOf(NOT_TOO_WARM))
        assertTrue(results.any { r -> r.items.any { it.id == 3L } }, "the light cap: ${results.ids()}")
        results.forEach { r -> assertFalse(r.items.any { it.id == 4L }, "the warm scarf: ${r.key()}") }
        assertMeetsAll(results, input, setOf(NOT_TOO_WARM))
    }

    @Test
    fun `on a cold day a scarf or hat comes only from the warmth accessory slot`() {
        val wardrobe = listOf(
            top(1, "T-Shirt"),
            item(2, "Bottom"),
            item(3, "Accessory", subcategoryName = "Scarf", warmthLevel = WarmthLevel.LIGHT),
            item(4, "Accessory", subcategoryName = "Hat/Cap", warmthLevel = WarmthLevel.LIGHT),
            item(5, "Accessory", subcategoryName = "Watch"),
        )
        val cold = assembleAll(engineInput(candidates = wardrobe, weather = weather(tempLow = 2.0, tempHigh = 6.0)), emptySet())
        assertTrue(cold.any { r -> r.items.any(Slots::isWarmthAccessory) }, "cold results: ${cold.ids()}")
        cold.forEach { r ->
            assertTrue(r.items.count(Slots::isWarmthAccessory) <= 1, "two warmth accessories: ${r.key()}")
        }
        assertTrue(
            cold.any { r -> r.items.any(Slots::isWarmthAccessory) && r.items.any { it.id == 5L } },
            "a scarf and a watch together: ${cold.ids()}",
        )
    }

    @Test
    fun `occasion applies to the mid-layer but not to outerwear`() {
        val work = EngineOccasion(1, "Work")
        val input = engineInput(
            candidates = listOf(
                top(1, "Shirt", occasions = setOf(1L)),
                top(2, "Sweater", WarmthLevel.MEDIUM, occasions = setOf(2L)),
                top(3, "Cardigan", WarmthLevel.LIGHT),
                item(4, "Bottom", subcategoryName = "Trousers", occasionIds = setOf(1L)),
                item(5, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.WARM, occasionIds = setOf(2L)),
            ),
            weather = weather(tempLow = 5.0, tempHigh = 9.0),
            occasion = work,
        )
        val results = assembleAll(input, setOf(OCCASION))
        assertTrue(results.isNotEmpty())
        results.forEach { r -> assertFalse(r.items.any { it.id == 2L }, "the off-occasion sweater: ${r.key()}") }
        assertTrue(results.any { r -> r.items.any { it.id == 3L } && r.items.any { it.id == 1L } }, "cardigan over shirt: ${results.ids()}")
        assertTrue(results.any { r -> r.items.any { it.id == 5L } }, "the coat is not occasion-filtered: ${results.ids()}")
        assertMeetsAll(results, input, setOf(OCCASION))
    }

    // =========================================================================
    // The mid-layer is not part of the core (diversity and exclusion)
    // =========================================================================

    private fun coldBaseCoreInput() = engineInput(
        candidates = listOf(
            top(1, "Shirt"),
            top(2, "Sweater", WarmthLevel.MEDIUM),
            item(3, "Bottom", subcategoryName = "Trousers"),
        ),
        weather = weather(tempLow = 5.0, tempHigh = 10.0),
    )

    @Test
    fun `a mid-layer does not make a second core for the same shirt and trousers`() {
        // The cold day needs the sweater: shirt + sweater + trousers has the base core shirt + trousers, and
        // the sweater as the only top is a different core.
        val results = engine.recommend(coldBaseCoreInput(), topN = 2, shownPage = false)
        assertEquals(2, results.size, "results: ${results.ids()}")
        val cores = results.map { it.core() }
        assertEquals(setOf(setOf(1L, 3L), setOf(2L, 3L)), cores.toSet(), "results: ${results.ids()}")
    }

    @Test
    fun `excluding a core also excludes it under a mid-layer`() {
        // A mild day: neither the shirt nor the cardigan is warm enough alone, so every outfit
        // layers the cardigan over a top. The tee and jeans are out of season, so shirt +
        // cardigan + trousers ranks first; its base core is shirt + trousers, so excluding the
        // unlayered shirt + trousers must push it down.
        val input = engineInput(
            candidates = listOf(
                top(1, "Shirt", WarmthLevel.LIGHT),
                top(2, "Cardigan", WarmthLevel.LIGHT),
                item(3, "Bottom", subcategoryName = "Trousers"),
                item(4, "Top", subcategoryName = "T-Shirt", warmthLevel = WarmthLevel.LIGHT, seasonNames = setOf("Summer")),
                item(5, "Bottom", subcategoryName = "Jeans", seasonNames = setOf("Summer")),
            ),
            weather = weather(tempLow = 10.0, tempHigh = 15.0),
            calendarSeason = "Fall",
        )
        val layered = setOf(1L, 2L, 3L)
        assertEquals(layered, engine.recommend(input, topN = 1, shownPage = false).first().key())
        val results = engine.recommend(input, topN = 1, exclude = setOf(setOf(1L, 3L)), shownPage = false)
        assertNotEquals(layered, results.first().key(), "results: ${results.ids()}")
    }

    @Test
    fun `a sweater worn as the only top stays in the core`() {
        val combo = OutfitCombo(listOf(top(2, "Sweater", WarmthLevel.MEDIUM), item(3, "Bottom", subcategoryName = "Trousers")), 1.0)
        assertEquals(setOf(2L, 3L), combo.core())
    }

    // =========================================================================
    // Open footwear on a cold day (resolution 12)
    // =========================================================================

    private fun shoeWardrobe(vararg shoes: Pair<Long, String>) = listOf(
        top(1, "T-Shirt"),
        top(2, "Shirt"),
        item(3, "Bottom", subcategoryName = "Jeans"),
        item(4, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.WARM),
    ) + shoes.map { (id, sub) -> item(id, "Footwear", subcategoryName = sub) }

    private fun List<OutfitCombo>.hasSandals() = any { r -> r.items.any { it.id == 6L } }

    @Test
    fun `no sandals at a cold low when boots are owned`() {
        val input = engineInput(
            candidates = shoeWardrobe(5L to "Boots", 6L to "Sandals"),
            weather = weather(tempLow = 4.0, tempHigh = 8.0),
        )
        val results = engine.recommend(input, topN = 10, shownPage = false)
        assertTrue(results.isNotEmpty())
        assertFalse(results.hasSandals(), "sandals on a cold day: ${results.ids()}")
        assertTrue(results.all { r -> r.items.any { it.id == 5L } })
    }

    @Test
    fun `sandals only at a cold low relaxes footwear and still shows no sandals`() {
        val input = engineInput(
            candidates = shoeWardrobe(6L to "Sandals", 7L to "Slippers"),
            weather = weather(tempLow = 4.0, tempHigh = 8.0),
        )
        val detailed = engine.recommendDetailed(input, topN = 10, shownPage = false)
        assertTrue(detailed.combos.isNotEmpty())
        assertTrue(FOOTWEAR in detailed.relaxed, "relaxed: ${detailed.relaxed}")
        detailed.combos.forEach { r -> assertTrue(r.items.none { it.outfitRole == "Footwear" }, r.key().toString()) }
    }

    @Test
    fun `sandals can appear at a mild low`() {
        val input = engineInput(
            candidates = shoeWardrobe(5L to "Boots", 6L to "Sandals"),
            weather = weather(tempLow = 12.0, tempHigh = 18.0),
        )
        val results = engine.recommend(input, topN = 20, shownPage = false)
        assertTrue(results.hasSandals(), "results: ${results.ids()}")
    }

    @Test
    fun `the open shoe rule does not apply with no temperatures known`() {
        val input = engineInput(candidates = shoeWardrobe(6L to "Sandals"))
        val results = engine.recommend(input, topN = 20, shownPage = false)
        assertTrue(results.hasSandals(), "results: ${results.ids()}")
    }

    @Test
    fun `meetsAll rejects an open shoe on a cold day whatever is kept`() {
        val input = engineInput(
            candidates = shoeWardrobe(5L to "Boots", 6L to "Sandals"),
            weather = weather(tempLow = 4.0, tempHigh = 8.0),
        )
        val plan = planDay(input)
        val outfit = listOf(top(1, "T-Shirt"), item(3, "Bottom", subcategoryName = "Jeans"), item(6, "Footwear", subcategoryName = "Sandals"))
        assertFalse(engine.meetsAll(outfit, plan, emptySet()))
    }

    @Test
    fun `no sandals in cool rain however mild the low`() {
        fun results(rain: Boolean, occasion: EngineOccasion? = null) = engine.recommend(
            engineInput(
                candidates = shoeWardrobe(5L to "Boots", 6L to "Sandals"),
                weather = weather(tempLow = 12.0, tempHigh = 18.0, isRaining = rain),
                occasion = occasion,
            ),
            topN = 20,
            shownPage = false,
        )
        assertTrue(results(rain = false).hasSandals())
        assertFalse(results(rain = true).hasSandals())
        assertTrue(results(rain = true, occasion = EngineOccasion(5, "Loungewear")).hasSandals())
    }

    // =========================================================================
    // Shorts in the cold, shoes for the occasion (#277)
    // =========================================================================

    private fun legs(vararg bottoms: EngineItem) = engineInput(
        candidates = listOf(top(1, "T-Shirt"), top(2, "Shirt"), item(4, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY)) + bottoms,
        weather = weather(tempLow = -4.0, tempHigh = 2.0),
    )

    private val shorts = item(7, "Bottom", subcategoryName = "Shorts")

    private fun EngineInput.showsShorts(): Boolean {
        val results = engine.recommend(this, topN = 20, shownPage = false)
        assertTrue(results.isNotEmpty())
        return results.any { r -> r.items.any { it.id == shorts.id } }
    }

    @Test
    fun `no shorts in the cold even under a warm coat`() {
        val input = legs(item(3, "Bottom", subcategoryName = "Jeans"), shorts)
        assertFalse(input.showsShorts())
        assertTrue(input.copy(weather = weather(tempLow = 12.0, tempHigh = 22.0)).showsShorts())
        assertTrue(input.copy(occasion = EngineOccasion(4, "Athletic")).showsShorts())
    }

    @Test
    fun `with nothing else clean shorts are still suggested`() {
        assertTrue(legs(shorts).showsShorts())
        assertTrue(legs(item(3, "Bottom", subcategoryName = "Jeans", isClean = false), shorts).showsShorts())
    }

    @Test
    fun `shoes for the occasion come before shoes for others`() {
        val formal = setOf(3L)
        fun shoes(vararg footwear: EngineItem) = engine.recommend(
            engineInput(
                candidates = listOf(
                    item(1, "Top", subcategoryName = "Shirt", occasionIds = formal),
                    item(3, "Bottom", subcategoryName = "Trousers/Slacks", occasionIds = formal),
                ) + footwear,
                occasion = EngineOccasion(3, "Formal"),
            ),
            topN = 1,
        ).single().items.single { it.outfitRole == "Footwear" }.id
        val casual = item(5, "Footwear", subcategoryName = "Sneakers", occasionIds = setOf(1L))
        val dress = item(6, "Footwear", subcategoryName = "Dress Shoes", occasionIds = formal)
        val untagged = item(7, "Footwear", subcategoryName = "Boots")
        assertEquals(6, shoes(casual, dress))
        assertEquals(7, shoes(casual, untagged))
        assertEquals(5, shoes(casual))
    }

    /** The one outfit suggested first from [items] at [low] to [high] °C. */
    private fun first(low: Double, high: Double, rain: Boolean, occasion: EngineOccasion?, vararg items: EngineItem): Set<Long> =
        engine.recommend(
            engineInput(candidates = items.toList(), weather = weather(tempLow = low, tempHigh = high, isRaining = rain), occasion = occasion),
            topN = 1,
        ).single().items.map { it.id }.toSet()

    @Test
    fun `outerwear for the occasion comes before outerwear for others`() {
        val formal = setOf(3L)
        val dress = item(1, "OnePiece", subcategoryName = "Dress", occasionIds = formal)
        val sporty = item(2, "Outerwear", subcategoryName = "Raincoat", warmthLevel = WarmthLevel.LIGHT, rainReady = true, occasionIds = setOf(1L))
        val trench = item(3, "Outerwear", subcategoryName = "Trench Coat", warmthLevel = WarmthLevel.LIGHT, rainReady = true, occasionIds = formal)
        val occasion = EngineOccasion(3, "Formal")
        assertEquals(setOf(1L, 3L), first(12.0, 16.0, rain = true, occasion, dress, sporty, trench))
        assertEquals(setOf(1L, 2L), first(12.0, 16.0, rain = true, occasion, dress, sporty))
    }

    @Test
    fun `a raincoat waits for rain`() {
        val raincoat = item(4, "Outerwear", subcategoryName = "Raincoat", warmthLevel = WarmthLevel.LIGHT, rainReady = true)
        val jacket = item(5, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT)
        val outfit = arrayOf(top(1, "Shirt"), item(3, "Bottom", subcategoryName = "Jeans"), raincoat, jacket)
        assertEquals(setOf(1L, 3L, 5L), first(12.0, 16.0, rain = false, null, *outfit))
        assertEquals(setOf(1L, 3L, 4L), first(12.0, 16.0, rain = true, null, *outfit))
    }

    @Test
    fun `trousers come before a summer skirt in the cold only`() {
        val skirt = item(2, "Bottom", subcategoryName = "Skirt", seasonNames = setOf("Spring", "Summer"))
        fun outOfPlace(high: Double, occasion: String? = null, item: EngineItem = skirt) = planDay(
            engineInput(emptyList(), weather = weather(tempLow = 0.0, tempHigh = high), occasion = occasion?.let { EngineOccasion(1, it) }),
        ).isOutOfPlace(item)
        assertTrue(outOfPlace(6.0))
        assertFalse(outOfPlace(12.0))
        assertFalse(outOfPlace(6.0, "Athletic"))
        assertFalse(outOfPlace(6.0, item = skirt.copy(seasonNames = setOf("All Season"))))
        assertFalse(outOfPlace(6.0, item = skirt.copy(seasonNames = emptySet())))
        val sweater = item(1, "Top", subcategoryName = "Sweater", warmthLevel = WarmthLevel.WARM)
        assertEquals(setOf(1L, 3L), first(0.0, 6.0, rain = false, null, sweater, skirt, item(3, "Bottom", subcategoryName = "Trousers/Slacks")))
        assertEquals(setOf(1L, 2L), first(0.0, 6.0, rain = false, null, sweater, skirt))
    }

    @Test
    fun `in the heat a tee comes before a sweatshirt`() {
        val sweatshirt = item(1, "Top", subcategoryName = "Sweatshirt", warmthLevel = WarmthLevel.LIGHT)
        val pants = item(3, "Bottom", subcategoryName = "Joggers/Sweatpants")
        fun outOfPlace(high: Double, item: EngineItem) =
            planDay(engineInput(emptyList(), weather = weather(tempLow = 18.0, tempHigh = high))).isOutOfPlace(item)
        assertEquals(listOf(true, false, false), listOf(outOfPlace(30.0, sweatshirt), outOfPlace(22.0, sweatshirt), outOfPlace(30.0, top(2, "T-Shirt"))))
        assertEquals(setOf(2L, 3L), first(21.0, 30.0, rain = false, null, sweatshirt, top(2, "T-Shirt"), pants))
        assertEquals(setOf(1L, 3L), first(21.0, 30.0, rain = false, null, sweatshirt, pants))
    }

    @Test
    fun `the right shoes are not dropped as a twin of the wrong ones`() {
        val gym = setOf(4L)
        fun sneakers(id: Long, occasions: Set<Long>) = item(
            id,
            "Footwear",
            subcategoryName = "Sneakers",
            subcategoryId = 50,
            colorFamilies = setOf("Neutral"),
            occasionIds = occasions,
        )
        val shoes = engine.recommend(
            engineInput(
                candidates = listOf(top(1, "T-Shirt", occasions = gym), item(3, "Bottom", subcategoryName = "Shorts", occasionIds = gym)) +
                    sneakers(5, setOf(1L)) + sneakers(6, gym),
                occasion = EngineOccasion(4, "Athletic"),
            ),
            topN = 1,
        ).single().items.single { it.outfitRole == "Footwear" }
        assertEquals(6, shoes.id)
    }

    @Test
    fun `a skirt for the cold is not dropped as a twin of a summer one`() {
        val sweater = item(1, "Top", subcategoryName = "Sweater", warmthLevel = WarmthLevel.WARM)
        fun skirt(id: Long, season: String) = item(
            id,
            "Bottom",
            subcategoryName = "Skirt",
            subcategoryId = 60,
            colorFamilies = setOf("Neutral"),
            seasonNames = setOf(season),
        )
        assertEquals(setOf(1L, 6L), first(0.0, 6.0, rain = false, null, sweater, skirt(5, "Summer"), skirt(6, "All Season")))
    }

    private fun accessories(topSub: String, occasion: EngineOccasion?, accessory: EngineItem) = engine.recommend(
        engineInput(
            candidates = listOf(top(1, topSub), item(3, "Bottom", subcategoryName = "Jeans"), item(5, "Footwear", subcategoryName = "Boots"), accessory),
            weather = weather(tempLow = 8.0, tempHigh = 14.0),
            occasion = occasion,
        ),
        topN = 20,
        shownPage = false,
    ).also { assertTrue(it.isNotEmpty()) }.any { combo -> combo.items.any { it.id == accessory.id } }

    @Test
    fun `accessories for other occasions stay home but a scarf goes with anything`() {
        val casual = setOf(1L)
        val formal = EngineOccasion(3, "Formal")
        val beanie = item(9, "Accessory", subcategoryName = "Hat/Cap", warmthLevel = WarmthLevel.LIGHT, occasionIds = casual)
        assertFalse(accessories("Shirt", formal, beanie))
        assertTrue(accessories("Shirt", EngineOccasion(1, "Casual"), beanie))
        assertTrue(accessories("Shirt", null, beanie))
        assertTrue(accessories("Shirt", formal, beanie.copy(occasionIds = emptySet())))
        assertTrue(accessories("Shirt", formal, beanie.copy(subcategoryName = "Scarf")))
    }

    @Test
    fun `a tie needs a shirt`() {
        val tie = item(9, "Accessory", subcategoryName = "Tie")
        assertTrue(accessories("Shirt", null, tie))
        assertFalse(accessories("T-Shirt", null, tie))
    }

    @Test
    fun `a warm tie without a shirt neither asks for warmth nor empties the page`() {
        // 12 C low: need 0.24, which only the tie's 0.25 reaches.
        for (sub in listOf("Tie", "Cufflinks")) {
            val tie = item(9, "Accessory", subcategoryName = sub, warmthLevel = WarmthLevel.LIGHT)
            val tees = engineInput(
                candidates = listOf(top(1, "T-Shirt"), top(2, "T-Shirt"), top(3, "T-Shirt"), item(4, "Bottom", subcategoryName = "Jeans"), tie),
                weather = weather(tempLow = 12.0, tempHigh = 14.0),
            )
            assertFalse(WARMTH in planDay(tees).active, sub)
            assertTrue(engine.recommendDetailed(tees).combos.isNotEmpty(), sub)

            // One shirt makes the warmth reachable, but not for a page of three: it relaxes, the page stays.
            val oneShirt = engine.recommendDetailed(tees.copy(candidates = tees.candidates + top(5, "Shirt")))
            assertTrue(WARMTH in planDay(tees.copy(candidates = tees.candidates + top(5, "Shirt"))).active, sub)
            assertTrue(WARMTH in oneShirt.relaxed, sub)
            assertEquals(3, oneShirt.combos.size, sub)
        }
    }

    @Test
    fun `with shirts a warm tie keeps the warmth`() {
        val input = engineInput(
            candidates = listOf(
                top(1, "Shirt"),
                top(2, "Shirt"),
                top(3, "Shirt"),
                item(4, "Bottom", subcategoryName = "Jeans"),
                item(9, "Accessory", subcategoryName = "Tie", warmthLevel = WarmthLevel.LIGHT),
            ),
            weather = weather(tempLow = 12.0, tempHigh = 14.0),
        )
        val result = engine.recommendDetailed(input)
        assertFalse(WARMTH in result.relaxed)
        assertTrue(result.combos.isNotEmpty() && result.combos.all { combo -> combo.items.any { it.id == 9L } })
    }

    // =========================================================================
    // Review findings: owned bound, warmth fit timing, duplicate removal
    // =========================================================================

    @Test
    fun `warm dresses and no coat keep warmth and meet the need`() {
        // 5 C low, 12 C high: need 0.52. Three WARM dresses (0.75) and no coat.
        val input = engineInput(
            candidates = (1L..3L).map { item(it, "OnePiece", subcategoryName = "Dress", warmthLevel = WarmthLevel.WARM) },
            weather = weather(tempLow = 5.0, tempHigh = 12.0),
        )
        val result = engine.recommendDetailed(input)
        assertTrue(WARMTH in planDay(input).active, "warmth is active")
        assertFalse(WARMTH in result.relaxed, "warmth is kept")
        assertTrue(result.combos.isNotEmpty())
        val need = planDay(input).warmthNeedClo!!
        result.combos.forEach { assertTrue(Warmth.outfitClo(it.items) >= need, "${it.key()} below the need") }
    }

    @Test
    fun `the warmth fit waits for shoes that add insulation`() {
        // Need 0.45 (6.75 C). Mandatory MEDIUM boots (0.45) meet it alone; four LIGHT coats would
        // overshoot. Judged before the boots, every coat beats "no coat" and fills a beam of 4.
        val input = engineInput(
            candidates = listOf(
                item(1, "Top", subcategoryName = "T-Shirt"),
                item(2, "Bottom", subcategoryName = "Jeans"),
                item(3, "Footwear", subcategoryName = "Boots", warmthLevel = WarmthLevel.MEDIUM),
            ) + (4L..7L).map { item(it, "Outerwear", subcategoryName = "Jacket", warmthLevel = WarmthLevel.LIGHT) },
            weather = weather(tempLow = 6.75, tempHigh = 12.0),
            // The coats were worn yesterday, so "no coat" never wins only by a tie.
            lastWornDates = (4L..7L).associateWith { ItemLastWorn(it, "2026-03-30") },
            today = LocalDate(2026, 3, 31),
        )
        val plan = planDay(input)
        assertEquals(setOf(FOOTWEAR, WARMTH, NOT_TOO_WARM), plan.active)
        val result = engine.assemble(
            input, topN = 1, exclude = emptySet(), random = null,
            coreBeam = OutfitRecommendationEngine.CORE_BEAM, beamPerCore = 4,
            plan = plan, kept = plan.active,
            context = StageTwoContext(plan.warmthNeedClo, false, false),
        )
        assertEquals(setOf(1L, 2L, 3L), result.single().key(), "the uncoated outfit with boots is on target")
    }

    @Test
    fun `duplicate removal keeps the only rain-ready boot`() {
        // Two black boots of one subcategory; the rain-ready one was worn yesterday, so it sorts behind.
        val black = listOf(ColorHex("#000000", "Neutral", share = 1.0, wearsAsNeutral = true))
        fun boot(id: Long, rainReady: Boolean) = item(
            id,
            "Footwear",
            subcategoryId = 9,
            subcategoryName = "Boots",
            colorHexes = black,
            colorFamilies = setOf("Neutral"),
            rainReady = rainReady,
        )
        // Three shirts, so a page of cores is feasible with rain kept only when the rain-ready boot survives.
        val input = engineInput(
            candidates = (5L..7L).map { top(it, "Shirt", WarmthLevel.LIGHT) } + listOf(
                item(2, "Bottom", subcategoryName = "Jeans", warmthLevel = WarmthLevel.MEDIUM),
                boot(3, rainReady = false),
                boot(4, rainReady = true),
            ),
            weather = weather(tempLow = 8.0, tempHigh = 12.0, isRaining = true),
            lastWornDates = mapOf(4L to ItemLastWorn(4L, "2026-03-30")),
            today = LocalDate(2026, 3, 31),
        )
        assertTrue(RAIN in planDay(input).active)
        val result = engine.recommendDetailed(input)
        assertFalse(RAIN in result.relaxed, "rain is kept")
        assertTrue(result.combos.isNotEmpty())
        result.combos.forEach { assertTrue(4L in it.key(), "${it.key()} lacks the rain-ready boot") }
    }

    @Test
    fun `shoes too warm for the day do not make the others look wrong`() {
        val casual = 1L
        val lounge = 5L
        fun page(withBoots: Boolean) = engine.recommendDetailed(
            engineInput(
                candidates = listOf(
                    item(1, "Top", subcategoryName = "T-Shirt"),
                    item(2, "Top", subcategoryName = "T-Shirt", subcategoryId = 2),
                    item(3, "Top", subcategoryName = "T-Shirt", subcategoryId = 3),
                    item(4, "Bottom", subcategoryName = "Jeans"),
                    item(5, "Footwear", subcategoryName = "Sneakers", occasionIds = setOf(casual)),
                ) + if (withBoots) {
                    listOf(item(6, "Footwear", subcategoryName = "Boots", occasionIds = setOf(lounge), warmthLevel = WarmthLevel.HEAVY))
                } else {
                    emptyList()
                },
                weather = weather(tempLow = 18.0, tempHigh = 26.0),
                occasion = EngineOccasion(lounge, "Loungewear"),
                // Not worn for a while, so the sneakers win against no shoes at all.
                today = LocalDate(2026, 3, 31),
                lastWornDates = mapOf(5L to ItemLastWorn(5L, "2026-02-19")),
            ),
        ).combos.map { combo -> combo.items.map { it.id }.toSet() to combo.score }

        val without = page(withBoots = false)
        assertTrue(without.any { (ids, _) -> 5L in ids }, "$without")
        assertEquals(without, page(withBoots = true))
    }

    private fun coldCloset() = listOf(
        item(1, "Top", subcategoryName = "Shirt"),
        item(2, "Top", subcategoryName = "T-Shirt"),
        item(3, "Top", subcategoryName = "Polo"),
        item(4, "Top", subcategoryName = "Sweater", warmthLevel = WarmthLevel.WARM),
        item(5, "Bottom", subcategoryName = "Jeans"),
        item(6, "Footwear", subcategoryName = "Boots"),
        item(7, "Outerwear", subcategoryName = "Blazer", warmthLevel = WarmthLevel.MEDIUM),
        item(8, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY),
    )

    private fun coldPage(low: Double, high: Double, occasion: String? = null, closet: List<EngineItem> = coldCloset(), rain: Boolean = false) =
        engine.recommendDetailed(
            engineInput(
                candidates = closet,
                weather = weather(tempLow = low, tempHigh = high, isRaining = rain),
                occasion = occasion?.let { EngineOccasion(1, it) },
            ),
        )

    @Test
    fun `a freezing day gets a coat and a blazer is not one`() {
        val page = coldPage(0.0, 6.0)
        assertEquals(emptySet<Requirement>(), page.relaxed)
        assertTrue(page.combos.isNotEmpty() && page.combos.all { combo -> combo.items.any { it.id == 8L } }, "${page.combos}")
    }

    @Test
    fun `no coat is asked for on a milder day or at the gym or at home`() {
        assertFalse(COAT in planDay(engineInput(coldCloset(), weather = weather(tempLow = 5.0, tempHigh = 9.0))).active)
        assertFalse(COAT in planDay(engineInput(coldCloset(), weather = weather(tempLow = 2.0, tempHigh = 10.0))).active)
        for (indoors in listOf("Athletic", "Loungewear")) {
            val input = engineInput(coldCloset(), weather = weather(tempLow = 0.0, tempHigh = 6.0), occasion = EngineOccasion(1, indoors))
            assertFalse(COAT in planDay(input).active, indoors)
        }
    }

    @Test
    fun `a coat in the wash is said and the outfits go without it`() {
        val page = coldPage(0.0, 6.0, closet = coldCloset().map { if (it.id == 8L) it.copy(isClean = false) else it })
        assertTrue(page.combos.isNotEmpty())
        assertTrue(COAT in page.relaxed && COAT in page.washWouldKeep, "${page.relaxed} ${page.washWouldKeep}")
    }

    @Test
    fun `lounging at home needs no rain gear`() {
        val closet = coldCloset() + item(9, "Outerwear", subcategoryName = "Raincoat", rainReady = true)
        fun active(occasion: String) = planDay(
            engineInput(closet, weather = weather(tempLow = 10.0, tempHigh = 14.0, isRaining = true), occasion = EngineOccasion(1, occasion)),
        ).active
        assertTrue(RAIN in active("Casual"))
        assertFalse(RAIN in active("Loungewear"))
    }

    @Test
    fun `a scarf stays off at the gym and at home unless it is tagged for that`() {
        fun left(vararg tags: Long): List<Boolean> {
            val scarf = item(10, "Accessory", subcategoryName = "Scarf", occasionIds = tags.toSet())
            return listOf("Athletic", "Loungewear", "Formal").map { occasion ->
                planDay(engineInput(coldCloset() + scarf, occasion = EngineOccasion(1, occasion))).isOffOccasion(scarf)
            }
        }
        assertEquals(listOf(true, true, false), left(2))
        assertEquals(listOf(true, true, false), left())
        assertEquals(listOf(false, false, false), left(1))
    }

    @Test
    fun `outerwear stays off at home unless it is for lounging`() {
        val lounge = 1L
        val rainJacket = item(9, "Outerwear", subcategoryName = "Raincoat", warmthLevel = WarmthLevel.MEDIUM, rainReady = true)
        fun page(
            jacket: EngineItem,
        ) = coldPage(9.0, 14.0, "Loungewear", listOf(item(1, "Top", subcategoryName = "T-Shirt"), item(2, "Bottom"), jacket), rain = true)
        val without = page(rainJacket)
        assertEquals(emptySet<Requirement>(), without.relaxed)
        assertEquals(listOf(setOf(1L, 2L)), without.combos.map { combo -> combo.items.map { it.id }.toSet() })
        assertTrue(page(rainJacket.copy(occasionIds = setOf(lounge))).combos.any { combo -> combo.items.any { it.id == 9L } })
    }
}
