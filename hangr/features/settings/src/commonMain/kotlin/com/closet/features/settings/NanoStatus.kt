package com.closet.features.settings

import shared.nano.NanoSetupProblem

/**
 * UI state for the Nano (on-device) AI model init sequence shown in the Settings AI section.
 *
 * Lifecycle:
 *   Idle → Checking → Downloading(pct)* → Ready
 *                  → Failed(problem)
 *                  → NotSupported
 *
 * [Downloading] may be emitted zero or more times between [Checking] and the terminal state.
 */
sealed class NanoStatus {
    /** Nothing was set up: AI is off, or another provider is chosen. */
    data object Idle : NanoStatus()

    /** checkStatus() is in progress. Show an indeterminate progress indicator. */
    data object Checking : NanoStatus()

    /**
     * Model download is in progress. [progressPct] is 0–100.
     * Show a determinate [LinearProgressIndicator].
     */
    data class Downloading(val progressPct: Int) : NanoStatus()

    /** Model is downloaded and ready for inference. Show a green checkmark. */
    data object Ready : NanoStatus()

    /** Setup failed. Show why ([problem], worded by the screen) in [MaterialTheme.colorScheme.error]. */
    data class Failed(val problem: NanoSetupProblem) : NanoStatus()

    /** The device does not meet hardware/software requirements for Gemini Nano. */
    data object NotSupported : NanoStatus()
}
