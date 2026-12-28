package com.closet.features.settings

import com.closet.core.data.ai.NanoAvailability
import shared.nano.NanoInitResult

/** The [NanoAvailability] to persist for a Nano init [result]; chat words its error from it. */
internal fun nanoAvailabilityFor(result: NanoInitResult): NanoAvailability = when (result) {
    is NanoInitResult.Success -> NanoAvailability.READY
    is NanoInitResult.Downloading -> NanoAvailability.DOWNLOADING
    NanoInitResult.NotSupported -> NanoAvailability.NOT_SUPPORTED
    is NanoInitResult.Failed -> NanoAvailability.FAILED
}
