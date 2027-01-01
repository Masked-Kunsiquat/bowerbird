package com.closet.features.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.closet.core.ui.theme.ClosetTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class BaseUrlFieldTest {
    /** An unencrypted address never gets an answer, so the field marks it while it is typed. */
    @Test fun anUnencryptedAddressIsMarked() = runComposeUiTest {
        var url by mutableStateOf("")
        setContent { ClosetTheme { BaseUrlField(url, { url = it }, "Base URL") } }
        onNodeWithText("has to start with https://", substring = true).assertExists()
        onNode(hasSetTextAction()).performTextReplacement("http://192.168.1.20:11434/v1")
        onNode(hasSetTextAction()).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        onNode(hasSetTextAction()).performTextReplacement("https://example.com/v1")
        onNode(hasSetTextAction()).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }
}
