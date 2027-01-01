package com.closet.features.outfits

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.model.OutfitEntity
import com.closet.core.data.model.OutfitWithItems
import com.closet.core.ui.theme.ClosetTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class OutfitsContentTest {
    private val done = mutableListOf<String>()
    private val walk = OutfitWithItems(OutfitEntity(id = 7, name = "Beach walk"), emptyList())

    private fun outfits(vararg outfits: OutfitWithItems, wearing: Long? = null, check: ComposeUiTest.() -> Unit) = runComposeUiTest {
        setContent {
            ClosetTheme {
                OutfitsContent(
                    outfits = outfits.toList(),
                    wearingOutfitId = wearing,
                    resolveImagePath = { null },
                    onCreateOutfit = { done += "add" },
                    onEditOutfit = { done += "edit $it" },
                    onGetSuggestions = { done += "suggest" },
                    onWearOutfit = { done += "wear $it" },
                    onDeleteOutfit = { done += "delete $it" },
                    snackbarHostState = SnackbarHostState(),
                )
            }
        }
        check()
    }

    @Test fun withoutOutfitsBothWaysToOneAreThere() = outfits {
        onNodeWithText("What should I wear?").performClick()
        onNodeWithContentDescription("Add outfit").performClick()
        assertEquals(listOf("suggest", "add"), done)
    }

    @Test fun wearSaysWhichOutfit() = outfits(walk) {
        onNodeWithContentDescription("Wear Beach walk today").performClick()
        assertEquals(listOf("wear 7"), done)
    }

    @Test fun nothingElseIsWornWhileOneIsSaved() = outfits(walk, wearing = 7) {
        onNodeWithContentDescription("Wear Beach walk today").assertIsNotEnabled()
    }

    @Test fun deletingAsksFirst() = outfits(walk) {
        onNodeWithContentDescription("More options for Beach walk").performClick()
        onNodeWithText("Delete outfit").performClick()
        assertEquals(emptyList(), done)
        onNodeWithTag("confirm-delete").performClick()
        assertEquals(listOf("delete 7"), done)
    }
}
