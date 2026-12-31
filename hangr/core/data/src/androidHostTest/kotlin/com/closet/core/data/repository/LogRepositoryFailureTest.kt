package com.closet.core.data.repository

import com.closet.core.data.dao.LogDao
import com.closet.core.data.time.SystemAppClock
import com.closet.core.data.util.AppError
import com.closet.core.data.util.DataResult
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

/** A write to the journal that fails is an answer, never an exception; being cancelled is not a failure. */
class LogRepositoryFailureTest {
    private val dao = mockk<LogDao>()
    private val repository = LogRepository(dao, SystemAppClock)

    private val writes: List<suspend () -> DataResult<Unit>> = listOf(
        { repository.updateNotesAndCondition(1, "note", null) },
        { repository.deleteLog(1) },
        { repository.setOotd(1, "2031-06-15") },
        { repository.clearOotd("2031-06-15") },
    )

    private fun everyWriteThrows(problem: Exception) {
        coEvery { dao.updateNotesAndCondition(any(), any(), any()) } throws problem
        coEvery { dao.deleteLogById(any()) } throws problem
        coEvery { dao.setOotd(any(), any()) } throws problem
        coEvery { dao.clearOotdForDate(any()) } throws problem
    }

    @Test fun aFailedWriteIsAnError() = runTest {
        everyWriteThrows(IllegalStateException("disk full"))
        // The kind decides what the screen says.
        writes.forEach { write -> assertIs<AppError.DatabaseError.QueryError>(assertIs<DataResult.Error>(write()).throwable) }
    }

    @Test fun aWriteThatWorksIsASuccess() = runTest {
        coJustRun { dao.updateNotesAndCondition(any(), any(), any()) }
        coJustRun { dao.deleteLogById(any()) }
        coJustRun { dao.setOotd(any(), any()) }
        coJustRun { dao.clearOotdForDate(any()) }
        writes.forEach { assertEquals(DataResult.Success(Unit), it()) }
        assertEquals(DataResult.Success(Unit), SuggestionWearer(repository, mockk()).undo(7))
        coVerify(exactly = 1) { dao.deleteLogById(7) }
    }

    @Test fun beingCancelledIsPassedOn() = runTest {
        everyWriteThrows(CancellationException())
        writes.forEach { write -> assertFailsWith<CancellationException> { write() } }
    }
}
