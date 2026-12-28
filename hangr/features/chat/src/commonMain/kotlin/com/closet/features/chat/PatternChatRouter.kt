package com.closet.features.chat

import com.closet.core.data.repository.LogRepository
import co.touchlab.kermit.Logger
import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.tools.inWords
import com.closet.core.data.dao.ClothingDao
import com.closet.core.data.dao.LogDao
import com.closet.core.data.time.AppClock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.char
import kotlinx.datetime.format.Padding
import kotlinx.datetime.minus

/**
 * Shared [ChatRouter]: uses a [LanguageDetector] to let only English through, a
 * [ChatIntentClassifier] to tell what kind of question it is (text patterns where that isn't
 * available), then answers stat queries directly from DAO results.
 *
 * Intercepts user messages that have unambiguous, data-only answers and returns
 * them directly from DAO queries without going through the RAG + provider pipeline.
 * Faster, zero token cost, works fully offline.
 *
 * Eight kinds are handled:
 * 1. "How many times have I worn [item]?" → [ClothingDao.getWearCountByName]
 * 2. "What haven't I worn in [N] days?"   → [ClothingDao.getItemsNotWornSince]
 * 3. "What did I wear on [date]?"         → [LogDao.getLogsForDateOnce]
 * 4. "What have I never worn?"            → [ClothingDao.getItemsNeverWorn]
 * 5. "What's in my laundry?"             → [ClothingDao.getItemsNeedingWash]
 * 6. "What did I wear last?"             → [LogDao.getMostRecentLog]
 * 7. "How many items do I own?"          → [ClothingDao.getItemCount]
 * 8. "What's my most worn item?"         → [ClothingDao.getMostWornItem]
 *
 * The item, date or period is read from the text by strict rules. When the kind isn't certain, a
 * detail can't be read, or the question asks for something narrower than the answer would say (a
 * month, "my most worn *jeans*", "which *shoes* have I never worn"), [ChatRouter.RouterResult.Unrouted] is returned and the caller
 * falls through to RAG: a wrong instant answer is worse than none.
 */
class PatternChatRouter(
    private val clothingDao: ClothingDao,
    private val logDao: LogDao,
    private val dateParser: ChatDateParser,
    private val languageDetector: LanguageDetector,
    private val clock: AppClock,
    private val classifier: ChatIntentClassifier,
) : ChatRouter {

    override suspend fun route(message: String): ChatRouter.RouterResult {
        // Language guard: only route if the message is confidently English.
        // Non-English or low-confidence input falls through to RAG, which handles
        // multilingual prompts naturally via the provider.
        if (!languageDetector.isEnglish(message)) return ChatRouter.RouterResult.Unrouted

        val lower = message.lowercase().replace('’', '\'').trim()
        if (ChatRouterPatterns.asksForAdvice(lower)) return ChatRouter.RouterResult.Unrouted
        var intent = classifier.classify(message) ?: patternIntent(lower)
        if (intent == ChatIntent.NONE && ChatRouterPatterns.plainlyAsksWhatIWore(lower)) intent = ChatIntent.WORN_ON
        if (intent != ChatIntent.WEAR_COUNT && ChatRouterPatterns.asksHowOften(lower)) intent = ChatIntent.NONE
        if ((intent == ChatIntent.NOT_WORN_SINCE || intent == ChatIntent.NEVER_WORN) && ChatRouterPatterns.asksWhatWasWorn(lower)) {
            intent = ChatIntent.NONE
        }
        val period = ChatRouterPatterns.mentionsPeriod(lower)
        val aKind = ChatRouterPatterns.asksAboutAKind(lower)
        val narrowed = period || aKind

        return when (intent) {
            ChatIntent.NONE           -> ChatRouter.RouterResult.Unrouted
            // These answers are about all the clothes, and all but the first about all time.
            ChatIntent.NOT_WORN_SINCE -> if (aKind) ChatRouter.RouterResult.Unrouted else routeNotWornSince(lower)
            ChatIntent.WORN_ON        -> routeWornOn(lower)
            // "What did I wear last Friday?" is about a day, "… last month" about neither.
            ChatIntent.LAST_OUTFIT    -> if (period) routeWornOn(lower) else routeLastOutfit()
            ChatIntent.WEAR_COUNT     -> if (period) ChatRouter.RouterResult.Unrouted else routeWearCount(lower)
            ChatIntent.NEVER_WORN     -> if (narrowed) ChatRouter.RouterResult.Unrouted else routeNeverWorn()
            ChatIntent.ITEM_COUNT     -> if (narrowed || ChatRouterPatterns.countsOnlySome(lower)) ChatRouter.RouterResult.Unrouted else routeItemCount()
            ChatIntent.NEEDS_WASH     -> if (narrowed) ChatRouter.RouterResult.Unrouted else routeNeedsWash()
            ChatIntent.MOST_WORN      ->
                if (period || ChatRouterPatterns.asksMostWornOfAKind(lower)) ChatRouter.RouterResult.Unrouted else routeMostWorn()
        }
    }

    // ── Pattern matching, for builds and phones without the classifier ─────────

    private fun patternIntent(lower: String): ChatIntent = when {
        // Order matters: neverWorn before notWornSince (both contain "worn")
        ChatRouterPatterns.matchesNeverWorn(lower)    -> ChatIntent.NEVER_WORN
        matchesWearCount(lower)                       -> ChatIntent.WEAR_COUNT
        ChatRouterPatterns.matchesNotWornSince(lower) -> ChatIntent.NOT_WORN_SINCE
        matchesWornOn(lower)                          -> ChatIntent.WORN_ON
        matchesNeedsWash(lower)                       -> ChatIntent.NEEDS_WASH
        matchesLastOutfit(lower)                      -> ChatIntent.LAST_OUTFIT
        matchesItemCount(lower)                       -> ChatIntent.ITEM_COUNT
        matchesMostWorn(lower)                        -> ChatIntent.MOST_WORN
        else                                          -> ChatIntent.NONE
    }

    private fun matchesWearCount(lower: String): Boolean =
        ("how many times" in lower || "wear count" in lower) &&
        ("worn" in lower || "wear" in lower)

    private fun matchesWornOn(lower: String): Boolean =
        "what did i wear on" in lower ||
        "what was i wearing on" in lower ||
        ChatRouterPatterns.matchesWoreOnInterrogative(lower)

    private fun matchesNeedsWash(lower: String): Boolean =
        "laundry" in lower ||
        "needs washing" in lower ||
        "needs to be washed" in lower ||
        "need to wash" in lower ||
        ("dirty" in lower && ("clothes" in lower || "items" in lower || "what" in lower))

    private fun matchesLastOutfit(lower: String): Boolean =
        "what did i wear last" in lower ||
        "what was i wearing last" in lower ||
        "last outfit" in lower ||
        "wore last" in lower ||
        "most recent outfit" in lower

    private fun matchesItemCount(lower: String): Boolean =
        ("how many" in lower && ("items" in lower || "clothes" in lower || "pieces" in lower)) ||
        "how big is my wardrobe" in lower ||
        "size of my wardrobe" in lower

    private fun matchesMostWorn(lower: String): Boolean =
        "most worn" in lower ||
        "wear the most" in lower ||
        "what do i wear most" in lower ||
        "most frequently worn" in lower

    // ── Routing handlers ─────────────────────────────────────────────────────

    private suspend fun routeWearCount(lower: String): ChatRouter.RouterResult {
        val itemName = ChatRouterPatterns.matchItemName(lower) ?: run {
            logger.d("ChatRouter: wear-count question, but no item name could be read")
            return ChatRouter.RouterResult.Unrouted
        }
        val result = clothingDao.getWearCountByName(itemName) ?: run {
            logger.d("ChatRouter: no item has that name")
            return ChatRouter.RouterResult.Unrouted
        }
        val timesLabel = if (result.wearCount == 1) "time" else "times"
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = "You've worn your ${result.name} ${result.wearCount} $timesLabel.",
                label = "Wear count",
                value = "${result.wearCount} $timesLabel",
                itemIds = listOf(result.id),
            )
        )
    }

    private suspend fun routeNotWornSince(lower: String): ChatRouter.RouterResult {
        // "since March", "a couple of weeks": a period, but not one we can count back.
        if (ChatRouterPatterns.mentionsUncountablePeriod(lower)) return ChatRouter.RouterResult.Unrouted
        val days = ChatRouterPatterns.parseDays(lower) ?: DEFAULT_UNWORN_DAYS
        // Use strict "> cutoffDate" semantics: an item last worn exactly `days` days ago
        // should appear in the results ("haven't worn in 30 days" includes day-30 boundary).
        // The DAO predicate is now "ol.date > :cutoffDate" (exclusive), so cutoffDate = today - days.
        val cutoffDate = clock.today().minus(days, DateTimeUnit.DAY).toString()
        val items = clothingDao.getItemsNotWornSince(cutoffDate)

        val itemsLabel = if (items.size == 1) "item" else "items"
        val text = if (items.isEmpty()) {
            "You've worn everything in the last $days days — nice work!"
        } else {
            "You have ${items.size} $itemsLabel you haven't worn in the last $days days."
        }
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = text,
                label = "Unworn for $days+ days",
                value = "${items.size} $itemsLabel",
                itemIds = items.map { it.id },
            )
        )
    }

    private suspend fun routeWornOn(lower: String): ChatRouter.RouterResult {
        val date = dateParser.parseDate(lower) ?: run {
            logger.d("ChatRouter: worn-on question, but no date could be read")
            return ChatRouter.RouterResult.Unrouted
        }
        val day = LocalDate.parse(date)
        if (day > clock.today()) return ChatRouter.RouterResult.Unrouted
        val logs = logDao.getLogsForDateOnce(date)
        val displayDate = formatDisplayDate(date)

        val text = when {
            logs.isEmpty() -> "No outfit was logged for ${day.inWords()}."
            else -> {
                val names = logs.mapNotNull { it.outfitName }.distinct()
                if (names.isEmpty()) "This is what you wore on ${day.inWords()}."
                else "On ${day.inWords()}, you wore: ${names.joinToString(", ")}."
            }
        }
        val outfitsLabel = if (logs.size == 1) "outfit" else "outfits"
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = text,
                label = "Worn on $displayDate",
                value = if (logs.isEmpty()) "Nothing logged" else "${logs.size} $outfitsLabel",
                itemIds = logs.flatMap { logDao.getItemIdsForLog(it.id) }.distinct(),
            )
        )
    }

    private suspend fun routeNeverWorn(): ChatRouter.RouterResult {
        val items = clothingDao.getItemsNeverWorn()
        val itemsLabel = if (items.size == 1) "item" else "items"
        val text = if (items.isEmpty()) {
            "You've worn everything in your wardrobe — impressive!"
        } else {
            "You have ${items.size} $itemsLabel you've never worn."
        }
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = text,
                label = "Never worn",
                value = "${items.size} $itemsLabel",
                itemIds = items.map { it.id },
            )
        )
    }

    private suspend fun routeNeedsWash(): ChatRouter.RouterResult {
        val items = clothingDao.getItemsNeedingWash()
        val itemsLabel = if (items.size == 1) "item" else "items"
        val text = if (items.isEmpty()) {
            "Your laundry is all clear — nothing needs washing."
        } else {
            "You have ${items.size} $itemsLabel in your laundry."
        }
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = text,
                label = "Needs washing",
                value = "${items.size} $itemsLabel",
                itemIds = items.map { it.id },
            )
        )
    }

    private suspend fun routeLastOutfit(): ChatRouter.RouterResult {
        val log = logDao.getMostRecentLog() ?: return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = "You haven't logged any outfits yet.",
                label = "Last worn",
                value = "Nothing logged",
            )
        )
        val displayDate = formatDisplayDate(log.date)
        val text = if (log.outfitId == null && log.outfitName == LogRepository.SUGGESTED_OUTFIT) {
            "The last outfit you logged was a suggested one, on $displayDate."
        } else if (log.outfitName != null) {
            "Your last logged outfit was ${log.outfitName} on $displayDate."
        } else {
            "Your last logged wear was on $displayDate."
        }
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = text,
                label = "Last worn",
                value = displayDate,
                itemIds = logDao.getItemIdsForLog(log.id),
            )
        )
    }

    private suspend fun routeItemCount(): ChatRouter.RouterResult {
        val count = clothingDao.getItemCount()
        val itemsLabel = if (count == 1) "item" else "items"
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = "You have $count $itemsLabel in your wardrobe.",
                label = "Wardrobe size",
                value = "$count $itemsLabel",
            )
        )
    }

    private suspend fun routeMostWorn(): ChatRouter.RouterResult {
        val result = clothingDao.getMostWornItem() ?: return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = "You haven't logged any wears yet.",
                label = "Most worn",
                value = "Nothing logged",
            )
        )
        val timesLabel = if (result.wearCount == 1) "time" else "times"
        return ChatRouter.RouterResult.Routed(
            ChatResponse.WithStat(
                text = "Your most worn item is the ${result.name}, worn ${result.wearCount} $timesLabel.",
                label = "Most worn",
                value = "${result.wearCount} $timesLabel",
                itemIds = listOf(result.id),
            )
        )
    }

    // ── Constants ─────────────────────────────────────────────────────────────

    companion object {
        private const val DEFAULT_UNWORN_DAYS = 30
    }
}

private val logger = Logger.withTag("ChatRouter")

private val DISPLAY_DATE_FORMAT = LocalDate.Format {
    monthName(MonthNames.ENGLISH_FULL)
    char(' ')
    day(padding = Padding.NONE)
    chars(", ")
    year()
}

/** Renders an ISO date as "April 4, 2026" (English regardless of locale); non-ISO input is returned unchanged. */
internal fun formatDisplayDate(isoDate: String): String = try {
    DISPLAY_DATE_FORMAT.format(LocalDate.parse(isoDate))
} catch (e: IllegalArgumentException) {
    isoDate
}
