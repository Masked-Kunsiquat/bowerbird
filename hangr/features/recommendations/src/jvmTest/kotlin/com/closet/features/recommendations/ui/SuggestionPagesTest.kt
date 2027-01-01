package com.closet.features.recommendations.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.closet.core.data.model.OccasionEntity
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.ui.theme.ClosetTheme
import com.closet.features.recommendations.RecommendationUiState
import com.closet.features.recommendations.SuggestionForm
import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.engine.item
import com.closet.features.recommendations.engine.key
import com.closet.features.recommendations.model.WeatherConditions
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SuggestionPagesTest {
    @Test fun askingForAnOccasionAndRain() = runComposeUiTest {
        var form = SuggestionForm(unit = TemperatureUnit.Fahrenheit)
        setContent {
            ClosetTheme { AskPage(form, listOf(OccasionEntity(id = 3, name = "Casual")), { form = it }, {}, {}, SnackbarHostState()) }
        }
        onNodeWithText("Any").assertIsSelected()
        onNodeWithText("Casual").performClick()
        assertEquals(3, form.occasionId)
        onNodeWithText("Raining").performClick()
        assertEquals(true, form.isRaining)
        onNodeWithText("Low").performTextInput("4x")
        assertEquals("", form.low)
        onNodeWithText("Low").performTextInput("40")
        assertEquals("40", form.low)
    }

    @Test fun anOutfitSaysWhatWasAskedAndWhichPieceIsInTheWash() = runComposeUiTest {
        val shirt = item(1, "Top").copy(name = "Blue shirt", isClean = false)
        val combo = OutfitCombo(listOf(shirt, item(2, "Bottom").copy(name = "Chinos")), 1.0)
        val done = mutableListOf<String>()
        setContent {
            ClosetTheme {
                SuggestionsPage(
                    results = RecommendationUiState.Results(listOf(combo), 3, WeatherConditions(5.0, 10.0, true, false), includeWash = true),
                    occasionName = "Casual",
                    unit = TemperatureUnit.Fahrenheit,
                    resolveImage = { null },
                    worn = emptySet(),
                    saved = setOf(combo.key()),
                    onChange = { done += "change" },
                    onWearToday = { done += "wear" },
                    onSave = { done += "save" },
                    onShowOthers = { done += "others" },
                    onBack = {},
                    snackbar = SnackbarHostState(),
                )
            }
        }
        onNodeWithText("Casual · 41 to 50 °F · rain · pieces in the wash too").assertExists()
        // One item for a screen reader: the name with the wash.
        onNodeWithText("Blue shirt").assert(hasText("In the wash"))
        onNodeWithText("Saved").assertIsNotEnabled()
        listOf("Change", "Wear today", "Show others").forEach { onNodeWithText(it).performClick() }
        assertEquals(listOf("change", "wear", "others"), done)
    }
}
