package com.closet.features.outfits

import com.closet.features.outfits.resources.Res
import com.closet.features.outfits.resources.journal_forecast_temp_range
import com.closet.features.outfits.resources.outfits_gallery_piece_count
import com.closet.features.outfits.resources.outfits_picker_add
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

class OutfitsStringsTest {

    @Test
    fun pickerCountsThePieces() = runTest {
        assertEquals("Add 1 piece", getPluralString(Res.plurals.outfits_picker_add, 1, 1))
        assertEquals("Add 3 pieces", getPluralString(Res.plurals.outfits_picker_add, 3, 3))
    }

    @Test
    fun anOutfitCountsItsPieces() = runTest {
        assertEquals("1 piece", getPluralString(Res.plurals.outfits_gallery_piece_count, 1, 1))
        assertEquals("4 pieces", getPluralString(Res.plurals.outfits_gallery_piece_count, 4, 4))
    }

    @Test
    fun forecastTempRangeUsesTwoArguments() = runTest {
        assertEquals("18° / 9°", getString(Res.string.journal_forecast_temp_range, "18°", "9°"))
    }
}
