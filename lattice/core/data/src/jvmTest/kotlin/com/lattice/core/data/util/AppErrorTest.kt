package com.lattice.core.data.util

import kotlin.test.Test
import kotlin.test.assertIs
import shared.base.result.DataResult
import shared.base.result.getOrThrow

class AppErrorTest {
    /** The reminder workers and the suggestion run catch `Exception`: an AppError must land there. */
    @Test fun anAppErrorFromGetOrThrowIsCaughtAsException() {
        val result: DataResult<Int> = DataResult.Error(AppError.DatabaseError.QueryError(IllegalStateException("disk")))
        val caught = try {
            result.getOrThrow()
            null
        } catch (e: Exception) {
            e
        }
        assertIs<AppError.DatabaseError.QueryError>(caught)
    }
}
