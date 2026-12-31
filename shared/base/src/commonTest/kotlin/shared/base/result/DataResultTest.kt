package shared.base.result

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DataResultTest {
    @Test fun successGivesItsValue() {
        assertEquals(3, DataResult.Success(3).getOrThrow())
    }

    @Test fun anErrorThrowsItsOwnCause() {
        val cause = IllegalStateException("disk")
        val result: DataResult<Int> = DataResult.Error(cause)
        assertEquals(cause, assertFailsWith<IllegalStateException> { result.getOrThrow() })
    }
}
