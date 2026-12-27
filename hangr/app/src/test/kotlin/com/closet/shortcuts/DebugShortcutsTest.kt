package com.closet.shortcuts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The debug build has its own application id, so it needs its own copy of the shortcuts. */
class DebugShortcutsTest {

    private fun shortcuts(sourceSet: String) = File("src/$sourceSet/res/xml/shortcuts.xml").readText()
        .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        .replace(Regex("\\s+"), " ")

    @Test fun theDebugCopyDiffersOnlyInTheAppItOpens() {
        val main = shortcuts("main")
        assertTrue(main, "android:targetPackage=\"com.closet\"" in main)
        assertEquals(
            main.replace("android:targetPackage=\"com.closet\"", "android:targetPackage=\"com.closet.debug\""),
            shortcuts("debug"),
        )
    }
}
