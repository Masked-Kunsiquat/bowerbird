package com.closet.features.chat

import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.dao.LogDao
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.data.repository.LogRepository
import com.closet.core.data.time.FixedAppClock
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private class FakeLanguageDetector(private val english: Boolean) : LanguageDetector {
    val seen = mutableListOf<String>()
    override suspend fun isEnglish(text: String): Boolean {
        seen += text
        return english
    }
}

private class FakeClassifier(private val intent: ChatIntent?) : ChatIntentClassifier {
    override suspend fun classify(message: String) = intent
}

class PatternChatRouterTest {
    private val clock = FixedAppClock(kotlin.time.Instant.parse("2031-06-15T12:00:00Z"))
    private val clothingDao = mockk<ClothingDao>()
    private val logDao = mockk<LogDao>()

    @Test fun nonEnglishMessage_isUnrouted_andTouchesNoDao() = runTest {
        val detector = FakeLanguageDetector(english = false)
        val router = PatternChatRouter(clothingDao, logDao, RegexChatDateParser(clock), detector, clock, FakeClassifier(null))
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route("¿Cuántas prendas tengo?"))
        assertEquals(listOf("¿Cuántas prendas tengo?"), detector.seen) // original text, not lowercased
        confirmVerified(clothingDao, logDao)
    }

    @Test fun nonEnglishDetector_blocksAMessageThatWouldOtherwiseRoute() = runTest {
        val detector = FakeLanguageDetector(english = false)
        val router = PatternChatRouter(clothingDao, logDao, RegexChatDateParser(clock), detector, clock, FakeClassifier(null))
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route("How many items do I own?"))
        assertEquals(listOf("How many items do I own?"), detector.seen)
        confirmVerified(clothingDao, logDao)
    }

    @Test fun englishItemCount_isRoutedFromDao() = runTest {
        coEvery { clothingDao.getItemCount() } returns 3
        val router = PatternChatRouter(clothingDao, logDao, RegexChatDateParser(clock), FakeLanguageDetector(english = true), clock, FakeClassifier(null))
        val result = router.route("How many items do I own?") as ChatRouter.RouterResult.Routed
        val stat = result.response as ChatResponse.WithStat
        assertEquals("You have 3 items in your wardrobe.", stat.text)
        assertEquals("Wardrobe size", stat.label)
        assertEquals("3 items", stat.value)
    }

    @Test fun englishUnmatchedMessage_isUnrouted() = runTest {
        val router = PatternChatRouter(clothingDao, logDao, RegexChatDateParser(clock), FakeLanguageDetector(english = true), clock, FakeClassifier(null))
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route("Suggest something for a wedding"))
    }

    @Test fun notWornSince_usesTheClockDateForTheCutoff() = runTest {
        coEvery { clothingDao.getItemsNotWornSince(any()) } returns emptyList()
        val router = PatternChatRouter(clothingDao, logDao, RegexChatDateParser(clock), FakeLanguageDetector(english = true), clock, FakeClassifier(null))
        router.route("Show clothes I haven't worn in 30 days")
        // 30 days before 2031-06-15
        coVerify { clothingDao.getItemsNotWornSince("2031-05-16") }
    }

    // ─── With the classifier ──────────────────────────────────────────────────

    private fun router(intent: ChatIntent?) =
        PatternChatRouter(clothingDao, logDao, RegexChatDateParser(clock), FakeLanguageDetector(english = true), clock, FakeClassifier(intent))

    private suspend fun isUnrouted(intent: ChatIntent?, message: String) {
        assertEquals(ChatRouter.RouterResult.Unrouted, router(intent).route(message), message)
        confirmVerified(clothingDao, logDao)
    }

    @Test fun theClassifierDecides_alsoWithoutAnyPatternWord() = runTest {
        coEvery { clothingDao.getItemCount() } returns 3
        val result = router(ChatIntent.ITEM_COUNT).route("wardrobe size?") as ChatRouter.RouterResult.Routed
        assertEquals("3 items", (result.response as ChatResponse.WithStat).value)
    }

    @Test fun theWholeWardrobe_isStillCounted() = runTest {
        coEvery { clothingDao.getItemCount() } returns 3
        val questions = listOf(
            "Can you count how many items I own?",
            "How many items from my closet do I own?",
            "how many items do I own",
            "how many clothes do i have in total",
            "How many different pieces are in my closet?",
            "how many pieces of clothing do I have",
            "how many articles of clothing do i own",
            "how many of my items are in here",
        )
        for (question in questions) assertTrue(router(ChatIntent.ITEM_COUNT).route(question) is ChatRouter.RouterResult.Routed, question)
    }

    @Test fun theClassifiersNone_isNotOverruledByAPattern() = runTest {
        isUnrouted(ChatIntent.NONE, "How often should I do laundry?")
    }

    @Test fun wornOn_namesTheFullDate_andShowsTheClothes() = runTest {
        coEvery { logDao.getLogsForDateOnce("2030-11-14") } returns listOf(log(7, "2030-11-14"), log(8, "2030-11-14"))
        coEvery { logDao.getItemIdsForLog(7) } returns listOf(1, 2)
        coEvery { logDao.getItemIdsForLog(8) } returns listOf(2, 3)
        val result = router(ChatIntent.WORN_ON).route("What did I wear on November 14?") as ChatRouter.RouterResult.Routed
        val stat = result.response as ChatResponse.WithStat
        assertEquals("This is what you wore on Thursday, November 14, 2030.", stat.text)
        assertEquals(listOf(1L, 2L, 3L), stat.itemIds)
    }

    @Test fun lastOutfit_showsTheClothes() = runTest {
        coEvery { logDao.getMostRecentLog() } returns log(7, "2031-06-10")
        coEvery { logDao.getItemIdsForLog(7) } returns listOf(4, 5)
        val result = router(ChatIntent.LAST_OUTFIT).route("What did I wear last?") as ChatRouter.RouterResult.Routed
        assertEquals(listOf(4L, 5L), (result.response as ChatResponse.WithStat).itemIds)
    }

    @Test fun lastOutfit_onlyAnEntryWithoutASavedOutfitIsASuggestedOne() = runTest {
        suspend fun answer(outfitId: Long?): String {
            coEvery { logDao.getMostRecentLog() } returns log(7, "2031-06-10").copy(outfitId = outfitId, outfitName = LogRepository.SUGGESTED_OUTFIT)
            coEvery { logDao.getItemIdsForLog(7) } returns listOf(4, 5)
            val result = router(ChatIntent.LAST_OUTFIT).route("What did I wear last?") as ChatRouter.RouterResult.Routed
            return (result.response as ChatResponse.WithStat).text
        }
        assertTrue("was a suggested one" in answer(outfitId = null))
        assertTrue("was Suggested outfit" in answer(outfitId = 3))
    }

    private fun log(id: Long, date: String) = OutfitLogWithMeta(
        id = id, outfitId = null, date = date, isOotd = 0, notes = null, temperatureLow = null, temperatureHigh = null,
        weatherCondition = null, precipitationMm = null, windSpeedKmh = null, createdAt = "", outfitName = null, itemCount = 2, coverImage = null,
    )

    @Test fun lastFriday_isThatDay_notTheLastOutfit() = runTest {
        coEvery { logDao.getLogsForDateOnce(any()) } returns emptyList()
        val intents = listOf(ChatIntent.LAST_OUTFIT, ChatIntent.WORN_ON, ChatIntent.NONE, null)
        for (intent in intents) router(intent).route("What did I wear last Friday?")
        coVerify(exactly = 4) { logDao.getLogsForDateOnce("2031-06-13") }
        confirmVerified(clothingDao, logDao)
    }

    @Test fun whatTheAnswerWouldNotSay_isUnrouted() = runTest {
        isUnrouted(ChatIntent.LAST_OUTFIT, "What did I wear last month?")
        isUnrouted(ChatIntent.WORN_ON, "What did I wear in April 2026?")
        isUnrouted(ChatIntent.WORN_ON, "What should I wear on 2031-06-20?")
        isUnrouted(ChatIntent.WEAR_COUNT, "How many times did I wear it?")
        isUnrouted(ChatIntent.WEAR_COUNT, "How many times a week should I wear jeans?")
        isUnrouted(ChatIntent.WEAR_COUNT, "How many times have I worn my jeans this month?")
        isUnrouted(ChatIntent.MOST_WORN, "What's my most worn shirt?")
        isUnrouted(ChatIntent.NOT_WORN_SINCE, "What haven't I worn since March?")
        isUnrouted(ChatIntent.NOT_WORN_SINCE, "What haven't I worn in the last couple of weeks?")
        isUnrouted(ChatIntent.NOT_WORN_SINCE, "What haven't I worn in 5 weekdays?")
        isUnrouted(ChatIntent.NOT_WORN_SINCE, "What haven't I worn in 2147483648 months?")
        isUnrouted(ChatIntent.ITEM_COUNT, "How many items did I wear last week?")
        // About some of the clothes only.
        isUnrouted(ChatIntent.NOT_WORN_SINCE, "Which shoes haven't I worn in 30 days?")
        isUnrouted(ChatIntent.NEVER_WORN, "Which dresses have I never worn?")
        isUnrouted(ChatIntent.NEVER_WORN, "Is there anything black I've never worn?")
        isUnrouted(ChatIntent.ITEM_COUNT, "How many scarves do I own?")
        isUnrouted(ChatIntent.ITEM_COUNT, "How many winter clothes do I have?")
        for (intent in listOf(ChatIntent.ITEM_COUNT, null)) {
            isUnrouted(intent, "How many black items do I have?")
            isUnrouted(intent, "How many Northline items do I have?")
            isUnrouted(intent, "how many pieces from Northline do i own")
            isUnrouted(intent, "count how many Northline items I have")
        }
        isUnrouted(ChatIntent.NEEDS_WASH, "Are any of my work clothes dirty?")
        isUnrouted(null, "How many clothes do I have for the gym?")
        // Whatever the classifier says.
        isUnrouted(ChatIntent.NEEDS_WASH, "How often should I do laundry?")
        isUnrouted(ChatIntent.MOST_WORN, "How many times did I wear it?")
        isUnrouted(ChatIntent.MOST_WORN, "hey, how many times did I wear it?")
        isUnrouted(ChatIntent.WORN_ON, "What should I wear on Friday?")
        isUnrouted(ChatIntent.NONE, "What did I wear with my boots on Friday?")
        isUnrouted(ChatIntent.NOT_WORN_SINCE, "What have I worn lately?")
        isUnrouted(ChatIntent.NEVER_WORN, "What have I worn at least once?")
        // The same without the classifier.
        isUnrouted(null, "How often should I do laundry?")
        isUnrouted(null, "How many times did I wear it?")
        isUnrouted(null, "What goes with my most worn jeans?")
    }

    /** Everything the closet can be filtered by: the seeded categories, colors, materials and patterns. */
    @Test fun aSeededKindOfClothes_isNeverAnsweredForAllOfThem() = runTest {
        val garments = "T-Shirt, Tank Top, Blouse, Shirt, Polo, Sweater, Hoodie, Sweatshirt, Cardigan, Bodysuit, Jeans, Trousers, Slacks, Chinos, " +
            "Shorts, Skirt, Leggings, Joggers, Sweatpants, Jacket, Coat, Blazer, Vest, Raincoat, Trench Coat, Dress, Romper, Jumpsuit, Sneakers, " +
            "Boots, Sandals, Dress Shoes, Slippers, Belt, Hat, Cap, Scarf, Sunglasses, Watch, Jewelry, Tie, Cufflinks, Backpack, Tote, Crossbody, " +
            "Duffel, Sports Bra, Athletic Shorts, Track Jacket, Underwear, Bralette, Socks, Tights, One-Piece, Bikini, Rash Guard"
        val colors = "Black, White, Grey, Beige, Navy, Red, Royal Blue, Sky Blue, Forest Green, Olive, Mint, Burgundy, Pink, Orange, Yellow, " +
            "Purple, Brown, Tan, Charcoal, Cream, Denim, Teal"
        val materials = "Cotton, Polyester, Wool, Linen, Silk, Denim, Leather, Faux Leather, Suede, Velvet, Cashmere, Nylon, Spandex, Elastane, " +
            "Rayon, Viscose, Fleece, Chiffon, Satin, Corduroy, Jersey, Mesh, Modal, Bamboo"
        val patterns = "Striped, Plaid, Tartan, Checkered, Floral, Geometric, Animal Print, Abstract, Tie-Dye, Camouflage, Paisley, Polka Dot, " +
            "Houndstooth, Graphic, Color Block"
        for (kind in listOf(garments, colors, materials, patterns).flatMap { it.split(", ") }) {
            isUnrouted(ChatIntent.NOT_WORN_SINCE, "Which $kind items haven't I worn in 30 days?")
        }
    }

    @Test fun lately_isThirtyDays_alsoWithACurlyApostrophe() = runTest {
        coEvery { clothingDao.getItemsNotWornSince(any()) } returns emptyList()
        router(null).route("What haven\u2019t I worn lately?")
        coVerify { clothingDao.getItemsNotWornSince("2031-05-16") }
    }
}
