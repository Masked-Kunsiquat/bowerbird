package com.closet.features.settings

import com.closet.core.data.ai.NanoAvailability
import kotlin.test.Test
import kotlin.test.assertEquals
import shared.nano.NanoInitResult
import shared.nano.NanoSetupProblem

class NanoReadinessTest {
    @Test fun `each init result maps to its availability`() {
        assertEquals(NanoAvailability.READY, nanoAvailabilityFor(NanoInitResult.Success(tokenLimit = 4096)))
        assertEquals(NanoAvailability.DOWNLOADING, nanoAvailabilityFor(NanoInitResult.Downloading(progressPct = 40)))
        assertEquals(NanoAvailability.NOT_SUPPORTED, nanoAvailabilityFor(NanoInitResult.NotSupported))
        assertEquals(NanoAvailability.FAILED, nanoAvailabilityFor(NanoInitResult.Failed(NanoSetupProblem.BUSY)))
    }
}
