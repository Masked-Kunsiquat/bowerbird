package com.closet.features.wardrobe

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.model.BrandEntity
import com.closet.core.data.model.CategoryEntity
import com.closet.core.data.model.ColorEntity
import com.closet.core.data.model.SeasonEntity
import com.closet.core.data.model.SubcategoryEntity
import com.closet.core.ui.theme.ClosetTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ClothingFormContentTest {
    private val done = mutableListOf<String>()

    private val red = ColorEntity(1, "Red", "#FF0000")
    private val blue = ColorEntity(2, "Blue", "#0000FF")
    private val tops = CategoryEntity(id = 1, name = "Tops", sortOrder = 1)
    private val form = ClothingFormUiState(
        name = "Shirt",
        categories = listOf(tops, CategoryEntity(id = 2, name = "Shoes", sortOrder = 2)),
        category = tops,
        subcategories = listOf(SubcategoryEntity(1, 1, "T-shirt", 1), SubcategoryEntity(2, 1, "Polo", 2)),
        subcategory = SubcategoryEntity(1, 1, "T-shirt", 1),
        allColors = listOf(red, blue),
        selectedColors = listOf(red),
        allSeasons = listOf(SeasonEntity(1, "Spring", null), SeasonEntity(2, "Winter", null)),
        selectedSeasonIds = setOf(2),
    )

    private fun ComposeUiTest.show(state: ClothingFormUiState = form) = setContent {
        ClosetTheme {
            ClothingFormContent(
                uiState = state, onNameChange = {}, onBrandQueryChange = {}, onBrandSelect = {}, onManageBrands = {},
                onCategorySelect = { done += "category ${it?.name}" }, onSubcategorySelect = { done += "subcategory ${it?.name}" },
                onSizeSystemSelected = {}, onSizeValueSelected = {}, onPriceChange = {}, onDateChange = {}, onLocationChange = {}, onNotesChange = {},
                onStatusSelected = {}, onSeasonToggle = { done += "season $it" }, onOccasionToggle = {}, onMaterialToggle = {}, onPatternToggle = {},
                onWarmthOverrideSelected = { done += "warmth $it" }, onRainReadyOverrideSelected = {}, onImageClick = {}, onRemoveBackground = {},
                onRevertSegmentation = {}, onColorToggle = { done += "color ${it.name}" },
            )
        }
    }

    @Test fun savingAListChangesOnlyWhatWasTicked() = runComposeUiTest {
        show()
        onNodeWithText("Winter").performScrollTo().performClick()
        onNodeWithText("Spring").performClick()
        assertEquals(emptyList(), done)
        onNodeWithText("Save").performClick()
        assertEquals(listOf("season 1"), done)
    }

    @Test fun savingTheColorsUnchangedTouchesNone() = runComposeUiTest {
        show()
        onNodeWithText("Colors").performScrollTo().performClick()
        onNodeWithText("Save").performClick()
        onNodeWithText("Save").assertDoesNotExist()
        assertEquals(emptyList(), done)
    }

    @Test fun thePriceHasTheSignOfThePhonesCurrency() {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.UK)
        try {
            runComposeUiTest {
                show(form.copy(price = "12"))
                onNodeWithText("£", substring = true).assertExists()
                onNodeWithText("$", substring = true).assertDoesNotExist()
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test fun theCategoryGoesOnToItsSubcategories() = runComposeUiTest {
        show()
        onNodeWithText("Tops · T-shirt").performScrollTo().performClick()
        onNodeWithText("Shoes").performClick()
        onNodeWithText("Polo").performClick()
        assertEquals(listOf("category Shoes", "subcategory Polo"), done)
        onNodeWithText("Polo").assertDoesNotExist()
    }

    @Test fun withTheSubcategoryMissingTheCategoryCanStillBeChanged() = runComposeUiTest {
        show(form.copy(subcategory = null, isSubcategoryError = true))
        onNodeWithText("Tops").performScrollTo().performClick()
        onNodeWithText("Shoes").performClick()
        assertEquals(listOf("category Shoes"), done)
    }

    @Test fun colorsThatCameInWhileTheListWasOpenStay() {
        // 1 was there, the photo added 2 and 3 meanwhile.
        assertEquals(emptySet(), changedIn(shown = setOf(1), picked = setOf(1), current = setOf(1, 2, 3)))
        assertEquals(emptySet(), changedIn(shown = setOf(1), picked = setOf(1, 2), current = setOf(1, 2, 3)))
        assertEquals(setOf(1L, 4L), changedIn(shown = setOf(1), picked = setOf(4), current = setOf(1, 2, 3)))
        assertEquals(emptySet(), changedIn(shown = setOf(1), picked = emptySet(), current = setOf(2)))
    }

    @Test fun theSameSubcategoryAgainChangesNothing() = runComposeUiTest {
        show()
        onNodeWithText("Tops · T-shirt").performScrollTo().performClick()
        onNodeWithText("Tops").performClick()
        onNodeWithText("T-shirt").performClick()
        assertEquals(emptyList(), done)
    }

    @Test fun theSameCategoryAgainKeepsTheSubcategory() = runComposeUiTest {
        show()
        onNodeWithText("Tops · T-shirt").performScrollTo().performClick()
        onNodeWithText("Tops").performClick()
        onNodeWithText("Polo").assertExists()
        assertEquals(emptyList(), done)
    }

    @Test fun aBrandThatIsNotInTheListSaysWhatToDo() = runComposeUiTest {
        show(form.copy(brandQuery = "Acme", selectedBrandId = null, allBrands = listOf(BrandEntity(1, "Levi's", "levi's"))))
        onNodeWithText("Pick a brand from your list, or add this one with the gear").assertExists()
    }

    @Test fun aPickedBrandSaysNothing() = runComposeUiTest {
        show(form.copy(brandQuery = "Levi's", selectedBrandId = 1, allBrands = listOf(BrandEntity(1, "Levi's", "levi's"))))
        onNodeWithText("Pick a brand", substring = true).assertDoesNotExist()
    }
}
