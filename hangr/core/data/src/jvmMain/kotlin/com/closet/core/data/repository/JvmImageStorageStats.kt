package com.closet.core.data.repository

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sums the files under [imagesDir]. */
class JvmImageStorageStats(private val imagesDir: File) : ImageStorageStats {
    override suspend fun usedBytes(): Long = withContext(Dispatchers.IO) {
        imagesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
