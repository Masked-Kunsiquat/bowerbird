package com.closet.features.stats

import com.closet.features.stats.resources.Res
import com.closet.features.stats.resources.stats_cd_worn_pct
import com.closet.features.stats.resources.stats_never_worn_items
import com.closet.features.stats.resources.stats_show_all
import com.closet.features.stats.resources.stats_total_logs
import com.closet.features.stats.resources.stats_wear_badge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

class StatsStringsTest {

    @Test
    fun wornPctUsesPositionalArgs() = runTest {
        assertEquals("3 of 10 items worn", getString(Res.string.stats_cd_worn_pct, 3, 10))
    }

    @Test
    fun showAllSaysHowMany() = runTest {
        assertEquals("Show all 80", getString(Res.string.stats_show_all, 80))
    }

    @Test
    fun totalLogsPluralOne() = runTest {
        assertEquals("You've logged 1 outfit", getPluralString(Res.plurals.stats_total_logs, 1, 1))
    }

    @Test
    fun totalLogsPluralOther() = runTest {
        assertEquals("You've logged 4 outfits", getPluralString(Res.plurals.stats_total_logs, 4, 4))
    }

    @Test
    fun wearBadgePlural() = runTest {
        assertEquals("2 wears", getPluralString(Res.plurals.stats_wear_badge, 2, 2))
    }

    @Test
    fun neverWornCount() = runTest {
        assertEquals("5 items", getPluralString(Res.plurals.stats_never_worn_items, 5, 5))
        assertEquals("1 item", getPluralString(Res.plurals.stats_never_worn_items, 1, 1))
    }
}
