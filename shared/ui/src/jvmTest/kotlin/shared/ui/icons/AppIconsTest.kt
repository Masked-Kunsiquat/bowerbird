package shared.ui.icons

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import shared.ui.resources.Res

@OptIn(ExperimentalTestApi::class)
class AppIconsTest {
    private val icons: List<Pair<String, @Composable () -> Painter>> = listOf(
        "Back" to { AppIcons.Back },
        "Close" to { AppIcons.Close },
        "More" to { AppIcons.More },
        "Search" to { AppIcons.Search },
        "Edit" to { AppIcons.Edit },
        "Add" to { AppIcons.Add },
        "Info" to { AppIcons.Info },
        "ExpandMore" to { AppIcons.ExpandMore },
        "ChevronLeft" to { AppIcons.ChevronLeft },
        "ChevronRight" to { AppIcons.ChevronRight },
        "FromElsewhere" to { AppIcons.FromElsewhere },
        "Journal" to { AppIcons.Journal },
        "JournalFilled" to { AppIcons.JournalFilled },
        "People" to { AppIcons.People },
        "PeopleFilled" to { AppIcons.PeopleFilled },
        "Insights" to { AppIcons.Insights },
        "InsightsFilled" to { AppIcons.InsightsFilled },
        "Settings" to { AppIcons.Settings },
        "SettingsFilled" to { AppIcons.SettingsFilled },
        "Send" to { AppIcons.Send },
        "OpenInFull" to { AppIcons.OpenInFull },
        "CheckCircle" to { AppIcons.CheckCircle },
        "Warning" to { AppIcons.Warning },
        "Error" to { AppIcons.Error },
        "CircleMinus" to { AppIcons.CircleMinus },
        "CirclePlus" to { AppIcons.CirclePlus },
        "DragHandle" to { AppIcons.DragHandle },
        "Sort" to { AppIcons.Sort },
        "InPerson" to { AppIcons.InPerson },
        "Call" to { AppIcons.Call },
        "Messages" to { AppIcons.Messages },
    )

    /** A color, drawable or attr reference builds, then crashes on Android at first draw (#123). */
    @Test fun iconFilesArePlain() {
        val folder = File("src/commonMain/composeResources/drawable")
        val files = folder.listFiles().orEmpty().filter { it.extension == "xml" }
        assertEquals(31, files.size)
        for (file in files) {
            val xml = file.readText()
            assertTrue("android:fillColor=\"#000000\"" in xml, file.name)
            assertTrue("=\"@" !in xml && "=\"?" !in xml && "android:tint" !in xml, file.name)
        }
        // Right to left, the back arrow and the chevrons point the other way.
        for (name in listOf("arrow_back", "chevron_left", "chevron_right")) {
            assertTrue("android:autoMirrored=\"true\"" in File(folder, "$name.xml").readText(), name)
        }
    }

    /** Apache 2.0 4(a): the license travels with the icons, as a Compose resource packaged into the APK. */
    @Test fun theIconLicenseShipsAsAResource() = runBlocking {
        val text = Res.readBytes("files/licenses/material-symbols-LICENSE.txt").decodeToString()
        assertTrue(text.contains("Apache License") && text.contains("Version 2.0, January 2004") && text.contains("END OF TERMS AND CONDITIONS"))
    }

    @Test fun everyIconDraws() = runComposeUiTest {
        setContent { Column { icons.forEach { (name, painter) -> Icon(painter(), contentDescription = name) } } }
        icons.forEach { (name, _) -> onNodeWithContentDescription(name).assertExists() }
    }
}
