package com.lattice.meaning

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.lattice.core.data.search.MeaningRepository
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** Has new and changed entries read for search by meaning (#73), by [MeaningWorker]: it goes on when Lattice is left. */
class MeaningReading(context: Context, private val meanings: MeaningRepository) {
    private val context = context.applicationContext

    /** Watches the journal for as long as the app's process lives, also after something went wrong once. */
    suspend fun follow() {
        while (true) {
            try {
                watch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MeaningReading", "watching failed: ${e::class.java.simpleName}")
            }
            delay(TRY_AGAIN)
        }
    }

    private suspend fun watch() = meanings.waiting().collectLatest { entries ->
        if (entries.isEmpty()) return@collectLatest
        // Not while the journal is being saved and the screen changes, and not after each step of a worker that is reading.
        delay(SETTLE)
        val work = WorkManager.getInstance(context)
        // One that runs may be just ending, so this waits for its end. It isn't put behind it: if that one fails, Android fails both.
        val last = work.getWorkInfosForUniqueWorkFlow(WORK).first { all -> all.none { it.state == WorkInfo.State.RUNNING } }
        // One that waits will read everything.
        if (last.all { it.state.isFinished }) work.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<MeaningWorker>().build())
    }

    private companion object {
        const val WORK = "lattice-read-meanings"
        val SETTLE = 3.seconds
        val TRY_AGAIN = 5.minutes
    }
}
