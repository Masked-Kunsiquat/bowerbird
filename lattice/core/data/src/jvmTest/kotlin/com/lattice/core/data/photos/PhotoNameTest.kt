package com.lattice.core.data.photos

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoNameTest {
    /** A name from a backup becomes a file name: only the app's own kind may pass. */
    @Test fun onlyTheAppsOwnNamesPass() {
        assertTrue(isPhotoName("0b7e2c1a-5d3f-4a6b-9c8d-1e2f3a4b5c6d"))
        val wrong =
            listOf("", "../photo.key", "0b7e2c1a-5d3f-4a6b-9c8d-1e2f3a4b5c6d.jpg", "0B7E2C1A-5D3F-4A6B-9C8D-1E2F3A4B5C6D", "-".repeat(36), "a".repeat(36))
        for (name in wrong) assertFalse(isPhotoName(name), name)
    }
}
