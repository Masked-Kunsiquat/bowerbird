package com.closet.platform.gms.chat

import com.closet.core.data.time.AppClock
import com.closet.core.data.time.FixedAppClock
import com.closet.features.chat.ChatDateParser
import com.closet.features.chat.RegexChatDateParser
import com.google.mlkit.nl.entityextraction.DateTimeEntity
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractionParams
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.tasks.await
import kotlinx.datetime.toJavaZoneId
import timber.log.Timber

/**
 * GMS (full-flavor) [ChatDateParser]: uses ML Kit Entity Extraction to handle the full range of
 * natural date expressions ("yesterday", "last Monday", "3 days ago") that the regex parser
 * cannot handle. [RegexChatDateParser] goes first: what it reads has one meaning.
 *
 * The English model (~5.6 MB) is downloaded via Play Services on first use. The download is
 * triggered lazily in [init] so it's typically ready by the time the user first queries a date.
 */
class MlKitChatDateParser(private val clock: AppClock) : ChatDateParser {

    private val extractor = EntityExtraction.getClient(
        EntityExtractorOptions.Builder(EntityExtractorOptions.ENGLISH).build(),
    )

    init {
        // Trigger model download in the background so it's ready on first query.
        extractor.downloadModelIfNeeded()
            .addOnFailureListener { e ->
                Timber.w(e, "ChatDateParser: entity extraction model download failed")
            }
    }

    /**
     * Parses a date from [text], returning an ISO date string (`YYYY-MM-DD`) or `null`.
     *
     * Tries [RegexChatDateParser] first, then ML Kit Entity Extraction with a reference time of
     * "now" so relative expressions resolve correctly.
     */
    override suspend fun parseDate(text: String): String? {
        // One (instant, zone) pair per request, shared by ML Kit and the regex parser, so a
        // request that straddles midnight can't resolve "today" two different ways.
        val now = clock.now()
        val zone = clock.timeZone()
        RegexChatDateParser(FixedAppClock(now, zone)).parseDate(text)?.let { return it }
        return try {
            val params = EntityExtractionParams.Builder(text)
                .setEntityTypesFilter(setOf(Entity.TYPE_DATE_TIME))
                .setPreferredLocale(Locale.US)
                .setReferenceTime(now.toEpochMilliseconds())
                .setReferenceTimeZone(zone.toJavaUtilTimeZone())
                .build()

            val annotations = extractor.annotate(params).await()

            annotations
                .flatMap { it.entities }
                .filterIsInstance<DateTimeEntity>()
                .filter { it.dateTimeGranularity >= DateTimeEntity.GRANULARITY_DAY }
                .firstOrNull()
                ?.let { entity ->
                    Instant.ofEpochMilli(entity.timestampMillis)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                        .format(DateTimeFormatter.ISO_LOCAL_DATE)
                }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Timber.w(e, "ChatDateParser: ML Kit annotation failed")
            null
        }
    }
}

/**
 * Lossless conversion for ML Kit's reference zone. `java.util.TimeZone.getTimeZone(String)` maps an
 * unrecognised id such as a fixed offset "+05:30" to GMT; going through `ZoneId` keeps both fixed
 * offsets and named zones (with their DST rules).
 */
internal fun kotlinx.datetime.TimeZone.toJavaUtilTimeZone(): java.util.TimeZone =
    java.util.TimeZone.getTimeZone(toJavaZoneId())
