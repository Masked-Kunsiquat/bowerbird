package com.closet.features.recommendations.engine

import com.closet.core.data.weather.WarmthLevel
import com.closet.features.recommendations.engine.OutfitRecommendationEngine.Companion.BEAM_PER_CORE
import com.closet.features.recommendations.engine.OutfitRecommendationEngine.Companion.CORE_BEAM
import com.closet.features.recommendations.engine.OutfitRecommendationEngine.Companion.TOP_N
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two-stage engine (#147): `feasiblePageSize` is a shortcut for the size of a default [TOP_N]
 * page, so it must equal `assemble(...).size` for every set of kept requirements.
 */
class FeasiblePageSizeTest {

    private val engine = OutfitRecommendationEngine()

    private fun Set<Requirement>.subsets(): List<Set<Requirement>> =
        fold(listOf(emptySet())) { acc, requirement -> acc + acc.map { it + requirement } }

    /** Asserts the equivalence over every subset of the day's active requirements; returns the sizes. */
    private fun assertEquivalent(name: String, input: EngineInput): List<Int> {
        val plan = planDay(input)
        return plan.active.subsets().map { kept ->
            val expected = engine.assemble(input, TOP_N, emptySet(), null, CORE_BEAM, BEAM_PER_CORE, plan, kept).size
            assertEquals(expected, engine.feasiblePageSize(input, plan, kept), "$name with $kept kept")
            expected
        }
    }

    private val work = EngineOccasion(1, "Work")

    /** Many cores (the shortcut path): base tops, mid-layers, bottoms, a OnePiece, rain gear, a scarf. */
    private val fullWardrobe = listOf(
        item(1, "Top", subcategoryName = "T-Shirt", warmthLevel = WarmthLevel.LIGHT, occasionIds = setOf(1L)),
        item(2, "Top", subcategoryName = "Shirt", warmthLevel = WarmthLevel.LIGHT, occasionIds = setOf(2L)),
        item(3, "Top", subcategoryName = "Polo", warmthLevel = WarmthLevel.LIGHT),
        item(4, "Top", subcategoryName = "Sweater", warmthLevel = WarmthLevel.WARM, occasionIds = setOf(1L)),
        item(5, "Top", subcategoryName = "Hoodie", warmthLevel = WarmthLevel.MEDIUM, occasionIds = setOf(2L)),
        item(10, "Bottom", subcategoryName = "Jeans", warmthLevel = WarmthLevel.MEDIUM, occasionIds = setOf(1L)),
        item(11, "Bottom", subcategoryName = "Shorts", warmthLevel = WarmthLevel.NONE, occasionIds = setOf(2L)),
        item(12, "OnePiece", subcategoryName = "Dress", warmthLevel = WarmthLevel.LIGHT, occasionIds = setOf(2L)),
        item(20, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY),
        item(21, "Outerwear", subcategoryName = "Raincoat", warmthLevel = WarmthLevel.LIGHT, rainReady = true),
        item(30, "Footwear", subcategoryName = "Sneakers"),
        item(31, "Footwear", subcategoryName = "Rain Boots", rainReady = true),
        item(40, "Accessory", subcategoryName = "Scarf", warmthLevel = WarmthLevel.MEDIUM),
    )

    /** Few cores (the fallback path): one base top, a mid-layer, one bottom, a OnePiece. */
    private val smallWardrobe = listOf(
        item(1, "Top", subcategoryName = "T-Shirt", warmthLevel = WarmthLevel.LIGHT, occasionIds = setOf(2L)),
        item(4, "Top", subcategoryName = "Cardigan", warmthLevel = WarmthLevel.HEAVY),
        item(10, "Bottom", subcategoryName = "Jeans", warmthLevel = WarmthLevel.MEDIUM, occasionIds = setOf(1L)),
        item(12, "OnePiece", subcategoryName = "Dress", warmthLevel = WarmthLevel.LIGHT, occasionIds = setOf(2L)),
        item(20, "Outerwear", subcategoryName = "Coat", warmthLevel = WarmthLevel.HEAVY),
        item(21, "Outerwear", subcategoryName = "Raincoat", warmthLevel = WarmthLevel.LIGHT, rainReady = true),
        item(30, "Footwear", subcategoryName = "Rain Boots", rainReady = true),
    )

    private fun withoutFootwear(items: List<EngineItem>) = items.filter { it.outfitRole != "Footwear" }

    private val coldRain = weather(tempLow = 2.0, tempHigh = 6.0, isRaining = true, isWindy = true)
    private val mildRain = weather(tempLow = 12.0, tempHigh = 16.0, isRaining = true)
    private val hot = weather(tempLow = 24.0, tempHigh = 31.0)

    @Test
    fun `the shortcut equals assemble on a full wardrobe`() {
        val sizes = listOf(
            assertEquivalent("cold rain at work", engineInput(fullWardrobe, weather = coldRain, occasion = work)),
            assertEquivalent("cold rain", engineInput(fullWardrobe, weather = coldRain)),
            assertEquivalent("mild rain without shoes", engineInput(withoutFootwear(fullWardrobe), weather = mildRain)),
            assertEquivalent("hot at work", engineInput(fullWardrobe, weather = hot, occasion = work)),
            assertEquivalent("no weather", engineInput(fullWardrobe)),
        ).flatten()
        assertTrue(TOP_N in sizes, "no subset filled the page: $sizes")
    }

    @Test
    fun `the shortcut equals assemble on a small wardrobe`() {
        val sizes = listOf(
            assertEquivalent("cold rain at work", engineInput(smallWardrobe, weather = coldRain, occasion = work)),
            assertEquivalent("cold rain without shoes", engineInput(withoutFootwear(smallWardrobe), weather = coldRain)),
            assertEquivalent("mild rain", engineInput(smallWardrobe, weather = mildRain, occasion = work)),
            assertEquivalent("hot", engineInput(smallWardrobe, weather = hot)),
        ).flatten()
        // The fallback path runs whenever fewer than TOP_N cores are feasible; some pages come up short.
        assertTrue(sizes.any { it < TOP_N }, "every page filled: $sizes")
    }

    private val kinds = listOf(
        "Top" to "T-Shirt", "Top" to "Shirt", "Top" to "Blouse", "Top" to "Sweater", "Bottom" to "Jeans", "Bottom" to "Shorts", "Bottom" to "Shorts",
        "OnePiece" to "Dress", "Outerwear" to "Coat", "Footwear" to "Sneakers", "Footwear" to "Slippers", "Accessory" to "Tie",
        "Accessory" to "Cufflinks", "Accessory" to "Scarf", "Accessory" to "Watch",
    )

    private fun Random.wardrobe() = List(nextInt(3, 13)) { i ->
        val (role, sub) = kinds.random(this)
        item(
            i + 1L,
            role,
            subcategoryName = sub,
            warmthLevel = if (nextInt(4) >
                0
            ) {
                WarmthLevel.NONE
            } else {
                WarmthLevel.entries.random(this)
            },
            rainReady = nextInt(5) == 0,
            isClean = nextInt(4) > 0,
            occasionIds = if (nextBoolean()) emptySet() else setOf(nextLong(1, 4)),
        )
    }

    private fun Random.input(): EngineInput {
        val low = nextInt(-5, 24).toDouble()
        val occasion = listOf(null, EngineOccasion(1, "Work"), EngineOccasion(2, "Athletic"), EngineOccasion(3, "Loungewear")).random(this)
        return engineInput(
            wardrobe(),
            weather = weather(low, low + nextInt(10), isRaining = nextBoolean(), isWindy = nextBoolean()),
            occasion = occasion,
            includeWash = nextBoolean(),
        )
    }

    @Test
    fun `on any wardrobe the shortcut equals assemble and a page is never lost to a requirement`() {
        var pages = 0
        for (seed in 1..1500) {
            val input = Random(seed).input()
            val anything = assertEquivalent("seed $seed", input).first()
            val result = engine.recommendDetailed(input)
            assertEquals(anything > 0, result.combos.isNotEmpty(), "seed $seed")
            if (anything > 0) pages++
        }
        assertTrue(pages > 100, "only $pages wardrobes had an outfit")
    }

    @Test
    fun `warmth is asked for exactly when an outfit of owned clothes can reach it`() {
        val asked = (1..1500).count { seed ->
            // Everything washed: what is owned is then what can be worn.
            val input = Random(seed).input().copy(includeWash = true)
            val plan = planDay(input)
            val need = plan.warmthNeedClo ?: 0.0
            val cool = plan.highC!! < Warmth.WARMTH_REQUIRED_BELOW_HIGH_C
            // At home the weather asks for no warmth.
            val atHome = input.occasion?.name == "Loungewear"
            val reachable = !atHome && need > 0.0 && cool && engine.feasiblePageSize(input, plan, setOf(Requirement.WARMTH)) > 0
            assertEquals(reachable, Requirement.WARMTH in plan.active, "seed $seed")
            reachable
        }
        assertTrue(asked in 150..1350, "asked $asked times")
    }
}
