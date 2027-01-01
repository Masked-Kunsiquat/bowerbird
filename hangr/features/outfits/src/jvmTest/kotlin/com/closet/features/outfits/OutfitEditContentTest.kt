package com.closet.features.outfits

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.ui.theme.ClosetTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class OutfitEditContentTest {
    private val done = mutableListOf<String>()

    private fun piece(id: Long, name: String) = ClothingItemDetail(
        item = ClothingItemEntity(id = id, name = name),
        category = null, subcategory = null, brand = null, sizeValue = null,
        colors = emptyList(), materials = emptyList(), seasons = emptyList(), occasions = emptyList(), patterns = emptyList(),
        wearCount = 0,
    )

    private val cap = piece(1, "Cap")
    private val scarf = piece(2, "Scarf")

    private fun builder(vararg pieces: ClothingItemDetail, check: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest {
        setContent {
            ClosetTheme {
                OutfitBuilderContent(
                    OutfitBuilderUiState(members = pieces.map { OutfitMember(it, null) }, isEditing = true),
                    resolveImagePath = { null },
                    onBack = {},
                    onSave = { done += "save" },
                    onNameChange = {},
                    onAddItems = { done += "add" },
                    onRemoveMember = { done += "remove $it" },
                    snackbarHostState = SnackbarHostState(),
                )
            }
        }
        check()
    }

    private fun picker(picked: Set<Long>, check: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest {
        setContent {
            ClosetTheme {
                WardrobePickerContent(
                    WardrobePickerUiState(items = listOf(cap, scarf), selectedItemIds = picked, isLoading = false),
                    resolveImagePath = { null },
                    onCategorySelect = {},
                    onSeasonSelect = {},
                    onToggleItem = { done += "toggle $it" },
                    onBack = {},
                    onConfirm = { done += "confirm" },
                )
            }
        }
        check()
    }

    @Test fun eachPieceIsTakenOutByName() = builder(cap, scarf) {
        onNodeWithContentDescription("Remove Scarf").performClick()
        onNodeWithText("Add pieces").performScrollTo().performClick()
        onNodeWithText("Save").performClick()
        assertEquals(listOf("remove 2", "add", "save"), done)
    }

    @Test fun anEmptyOutfitOnlyOffersToAdd() = builder {
        onNodeWithText("Save").assertIsNotEnabled()
        onNodeWithText("Add pieces").assertIsEnabled()
    }

    @Test fun aPickedPieceIsCheckedAndCounted() = picker(setOf(2)) {
        onNodeWithText("Cap").assertIsOff().performClick()
        onNodeWithText("Scarf").assertIsOn()
        onNodeWithText("Add 1 piece").performClick()
        assertEquals(listOf("toggle 1", "confirm"), done)
    }
}
