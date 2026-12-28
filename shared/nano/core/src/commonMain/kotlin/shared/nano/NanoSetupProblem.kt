package shared.nano

/** Why [NanoInitializer] could not set Gemini Nano up: a code; each app words it. */
enum class NanoSetupProblem {
    /** On-device AI didn't answer (a thrown status check, an unknown status). */
    UNREACHABLE,
    NOT_AVAILABLE,
    NEEDS_UPDATE,
    BUSY,
    QUOTA_EXCEEDED,
    DOWNLOAD_FAILED,
}
