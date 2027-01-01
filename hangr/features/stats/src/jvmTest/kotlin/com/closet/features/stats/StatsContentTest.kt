package com.closet.features.stats

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.dao.BreakdownRow
import com.closet.core.data.dao.CategorySubcategoryRow
import com.closet.core.data.dao.CostPerWearItem
import com.closet.core.data.dao.StatItem
import com.closet.core.data.dao.StatsOverview
import com.closet.core.ui.theme.ClosetTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** Stats stays short however large the wardrobe is: what grows with it opens on its own page. */
@OptIn(ExperimentalTestApi::class)
class StatsContentTest {
    private var costPages = 0
    private var neverWornPages = 0

    private val full = StatsUiState(
        loaded = true,
        overview = StatsOverview(totalItems = 85, wornItems = 81, neverWornItems = 4, totalValue = 4893.16),
        costPerWear = (1L..80L).map { CostPerWearItem(it, "Item $it", null, 10.0, 5, 2.0) },
        categorySubcategoryBreakdown = listOf(
            CategorySubcategoryRow("Bags", "Bags", 2),
            CategorySubcategoryRow("Tops", "Shirt", 13),
            CategorySubcategoryRow("Tops", "Sweater", 3),
        ),
        categoryWear = listOf(BreakdownRow("Tops", 452)),
        totalLogsCount = 120,
        neverWorn = (1L..4L).map { StatItem(it, "Unworn $it", null, 0) },
    )

    private fun ComposeUiTest.show(state: StatsUiState) = setContent {
        ClosetTheme {
            StatsContent(state, { null }, {}, {}, onShowCostPerWear = { costPages++ }, onShowNeverWorn = { neverWornPages++ })
        }
    }

    @Test fun onlyTheFirstFewOfALongListAreShown() = runComposeUiTest {
        show(full)
        onNodeWithText("Item 3").assertExists()
        onNodeWithText("Item 4").assertDoesNotExist()
        onNodeWithText("Show all 80").performScrollTo().performClick()
        assertEquals(1, costPages)
        onNodeWithText("Item 4").assertDoesNotExist()
    }

    @Test fun neverWornSaysHowManyAndOpensItsPage() = runComposeUiTest {
        show(full)
        onNodeWithText("Unworn 1").assertDoesNotExist()
        onNode(hasText("Never worn") and hasText("4 items")).performScrollTo().performClick()
        assertEquals(1, neverWornPages)
    }

    @Test fun aCategoryOpensToItsTypes() = runComposeUiTest {
        show(full)
        val collapsed = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed")
        onNodeWithText("Shirt").assertDoesNotExist()
        onNode(hasText("16") and hasText("Tops")).performScrollTo().assert(collapsed).performClick()
        onNodeWithText("Shirt").assertExists()
        // Nothing to open where the only type is the category itself.
        onNode(hasText("Bags")).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test fun anUnreadWardrobeIsNotCalledEmpty() = runComposeUiTest {
        show(StatsUiState())
        onNodeWithText("Your wardrobe is empty", substring = true).assertDoesNotExist()
    }

    @Test fun anEmptyWardrobeSaysSo() = runComposeUiTest {
        show(StatsUiState(loaded = true))
        onNodeWithText("Your wardrobe is empty", substring = true).assertExists()
    }

    /** Outfits whose clothes were all sold since still count as logged. */
    @Test fun loggedOutfitsAreCountedWithoutTheirClothes() = runComposeUiTest {
        show(full.copy(categoryWear = emptyList(), costPerWear = emptyList()))
        onNodeWithText("You've logged 120 outfits").assertExists()
    }

    @Test fun aPieceWornWithoutAnOutfitOpensTheWearCards() = runComposeUiTest {
        show(full.copy(totalLogsCount = 0))
        onNodeWithText("Cost per wear").assertExists()
        onNodeWithText("Worn by category").assertExists()
        onNodeWithText("You've logged", substring = true).assertDoesNotExist()
        onNodeWithText("Nothing worn in this period").assertDoesNotExist()
    }

    @Test fun withoutAnyWearTheCardSaysHowToStart() = runComposeUiTest {
        show(full.copy(totalLogsCount = 0, overview = full.overview.copy(wornItems = 0, neverWornItems = 85)))
        onNodeWithText("Nothing worn in this period").assertExists()
        onNodeWithText("Worn by category").assertDoesNotExist()
    }

    @Test fun theYearsListSaysWhichPeriodAlsoWhenEmpty() = runComposeUiTest {
        setContent { ClosetTheme { CostPerWearList(emptyList(), StatPeriod.THIS_YEAR, { null }, {}, {}) } }
        onNodeWithText("This year").assertExists()
    }

    @Test fun theLargestCategoryComesFirst() {
        assertEquals(listOf("Tops" to 16, "Bags" to 2), full.categorySubcategoryBreakdown.toOwnedCategories().map { it.label to it.count })
    }
}
