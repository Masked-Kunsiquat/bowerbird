package shared.backup

/** Why an encrypted backup, or the locks in it, can't be used: a code, which each app words. */
enum class BackupLockProblem {
    /** Not whole, not in order, or altered. */
    DAMAGED,

    /** Made by a later version of the app. */
    NEWER_VERSION,

    /** The phone could not give the memory that locking with a password takes. */
    NOT_ENOUGH_MEMORY,
}

/** Refuses an encrypted backup. [version] is the file's, set for [BackupLockProblem.NEWER_VERSION]. */
class BackupLockException(val problem: BackupLockProblem, val version: Int? = null, cause: Throwable? = null) : Exception(problem.name, cause)
