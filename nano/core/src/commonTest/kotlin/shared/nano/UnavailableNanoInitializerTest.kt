package shared.nano

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class UnavailableNanoInitializerTest {
    @Test fun emitsNotSupportedOnce() = runTest {
        assertEquals(listOf(NanoInitResult.NotSupported), UnavailableNanoInitializer.initNanoFlow().toList())
    }
}
