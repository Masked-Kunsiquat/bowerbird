package com.lattice.meaning

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.lattice.core.data.search.MeaningRepository
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Has new and changed entries read for search by meaning (#73), by [MeaningWorker]: it goes on when Lattice is left. */
class MeaningReading(context: Context, private val meanings: MeaningRepository) {
    private val context = context.applicationContext

    /** Watches the journal for as long as the app's process lives. */
    suspend fun follow() {
        // At the start the last process's worker may be waiting or already at work, and it reads everything there is. Later,
        // entries are only new once one was done: it may be just ending, so the next one waits for it instead of giving way.
        var policy = ExistingWorkPolicy.KEEP
        meanings.progress().map { it.isDone }.distinctUntilChanged().collectLatest { done ->
            if (!done) {
                // Not while the journal is being saved and the screen changes.
                delay(SETTLE)
                WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, OneTimeWorkRequestBuilder<MeaningWorker>().build())
                policy = ExistingWorkPolicy.APPEND_OR_REPLACE
            }
        }
    }

    private companion object {
        const val WORK = "lattice-read-meanings"
        val SETTLE = 3.seconds
    }
}
