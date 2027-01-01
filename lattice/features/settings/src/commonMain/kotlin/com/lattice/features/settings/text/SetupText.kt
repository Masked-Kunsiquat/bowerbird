package com.lattice.features.settings.text

import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.suggestions_setup_busy
import com.lattice.features.settings.resources.suggestions_setup_download_failed
import com.lattice.features.settings.resources.suggestions_setup_needs_update
import com.lattice.features.settings.resources.suggestions_setup_not_available
import com.lattice.features.settings.resources.suggestions_setup_quota_exceeded
import com.lattice.features.settings.resources.suggestions_setup_unreachable
import shared.nano.NanoSetupProblem
import shared.ui.text.UiText
import shared.ui.text.uiText

/** Completes "Couldn't set up suggestions: ..." for a failed Gemini Nano setup. */
internal fun NanoSetupProblem.text(): UiText = uiText(
    when (this) {
        NanoSetupProblem.UNREACHABLE -> Res.string.suggestions_setup_unreachable
        NanoSetupProblem.NOT_AVAILABLE -> Res.string.suggestions_setup_not_available
        NanoSetupProblem.NEEDS_UPDATE -> Res.string.suggestions_setup_needs_update
        NanoSetupProblem.BUSY -> Res.string.suggestions_setup_busy
        NanoSetupProblem.QUOTA_EXCEEDED -> Res.string.suggestions_setup_quota_exceeded
        NanoSetupProblem.DOWNLOAD_FAILED -> Res.string.suggestions_setup_download_failed
    },
)
