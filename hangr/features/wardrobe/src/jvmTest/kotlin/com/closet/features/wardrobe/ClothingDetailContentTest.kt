package com.closet.features.wardrobe

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.dao.ItemWearLog
import com.closet.core.data.model.BrandEntity
import com.closet.core.data.model.CategoryEntity
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.data.model.ColorEntity
import com.closet.core.data.model.SeasonEntity
import com.closet.core.data.model.SubcategoryEntity
import com.closet.core.ui.theme.ClosetTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ClothingDetailContentTest {
    private val done = mutableListOf<String>()

    private val scarf = ClothingItemDetail(
        item = ClothingItemEntity(id = 7, name = "Gray scarf", purchasePrice = 30.0, purchaseDate = "2025-05-04", purchaseLocation = "Flea market"),
        wearCount = 5,
        category = CategoryEntity(id = 1, name = "Accessories", sortOrder = 1),
        subcategory = SubcategoryEntity(id = 2, categoryId = 1, name = "Scarf", sortOrder = 1),
        brand = BrandEntity(id = 1, name = "Maple Row", normalizedName = "maple row"),
        sizeValue = null,
        colors = listOf(ColorEntity(1, "Gray", "#808080"), ColorEntity(2, "White", "#FFFFFF")),
        materials = emptyList(),
        seasons = listOf(SeasonEntity(1, "Fall", null), SeasonEntity(2, "Winter", null)),
        occasions = emptyList(),
        patterns = emptyList(),
    )

    private fun wears(count: Int) = (1..count).map { ItemWearLog(it.toLong(), "2026-12-%02d".format(20 - it), isOotd = 0, outfitName = "Outfit $it") }

    private fun ComposeUiTest.show(detail: ClothingItemDetail = scarf, wears: List<ItemWearLog> = emptyList(), nameCutShort: Boolean = false) = setContent {
        ClosetTheme {
            ClothingDetailContent(
                detail, sizeSystems = emptyList(), wearHistory = wears, image = null, isRedetecting = false, onToggleWash = { done += "wash" },
                onLogWear = { done += "wear" }, onPickStatus = { done += "status" }, onPick = { done += it.name }, onEdit = { done += "edit" },
                onOpenDay = { done += it }, onShowAllWears = { done += "all" }, nameCutShort = nameCutShort,
            )
        }
    }

    @Test fun eachDetailIsOneLineWithWhatIsPickedAndATapChangesIt() = runComposeUiTest {
        show()
        onNodeWithText("Accessories · Scarf").assertExists()
        onNodeWithText("Gray, White").performScrollTo().performClick()
        onNodeWithText("Fall, Winter").performScrollTo().performClick()
        onNodeWithText("Materials").performScrollTo().performClick()
        onNodeWithText("Status").performScrollTo().performClick()
        onNodeWithText("Flea market", substring = true).performScrollTo().performClick()
        assertEquals(listOf("COLORS", "SEASONS", "MATERIALS", "status", "edit"), done)
    }

    @Test fun theTilesSayTheWearsThePricePerWearAndTheWash() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Wears: 5").assertExists()
        onNodeWithContentDescription("Per wear: ", substring = true).assertExists()
        onNodeWithContentDescription("Wash: Clean").performScrollTo().performClick()
        assertEquals(listOf("wash"), done)
    }

    @Test fun threeWearsShowAndTheRestAreOnTheirOwnPage() = runComposeUiTest {
        show(wears = wears(4))
        onNodeWithText("Outfit 4").assertDoesNotExist()
        onNodeWithText("Outfit 3").performScrollTo().performClick()
        onNodeWithText("Show all 4").performScrollTo().performClick()
        assertEquals(listOf("2026-12-17", "all"), done)
    }

    @Test fun threeWearsNeedNoOtherPage() = runComposeUiTest {
        show(wears = wears(3))
        onNodeWithText("Show all", substring = true).assertDoesNotExist()
    }

    @Test fun aNameTheBarCutShortIsInFullUnderThePhoto() = runComposeUiTest {
        show(nameCutShort = true)
        onNodeWithText("Gray scarf").assertExists()
    }

    @Test fun theHeartSaysWhetherItIsOnAndTheMenuHoldsTheRest() = runComposeUiTest {
        setContent {
            ClosetTheme {
                Row {
                    PieceActions(
                        isFavorite = true,
                        onToggleFavorite = { done += "heart" },
                        onEdit = { done += "edit" },
                        onRedetectColors = null,
                        onDelete = { done += "delete" },
                    )
                }
            }
        }
        onNodeWithContentDescription("Favorite").assertIsOn().performClick()
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Re-detect colors").assertDoesNotExist()
        onNodeWithText("Delete").performClick()
        assertEquals(listOf("heart", "delete"), done)
    }
}
