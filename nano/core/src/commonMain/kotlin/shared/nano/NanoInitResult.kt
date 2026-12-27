package shared.nano

/**
 * Result type emitted by [NanoInitializer.initNanoFlow].
 *
 * The init sequence is: isAvailable() → download() (streaming progress) → getTokenLimit().
 * Progress events are emitted as a [kotlinx.coroutines.flow.Flow] of [Downloading] from
 * the implementation; the terminal event is always [Success], [Failed], or [NotSupported].
 */
sealed class NanoInitResult {
    /**
     * Nano is downloaded and ready. [tokenLimit] is how much text it takes; null when the phone
     * couldn't say, which is no reason not to use it.
     */
    data class Success(val tokenLimit: Int?) : NanoInitResult()

    /**
     * Model download is in progress. [progressPct] is 0–100.
     * Emitted as intermediate events from [NanoInitializer.initNanoFlow]; never the terminal result.
     */
    data class Downloading(val progressPct: Int) : NanoInitResult()

    /** Init failed; [problem] says why, and the settings screen words it. */
    data class Failed(val problem: NanoSetupProblem) : NanoInitResult()

    /** The device does not meet the hardware/software requirements for Gemini Nano. */
    data object NotSupported : NanoInitResult()
}
