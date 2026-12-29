package com.lattice.core.data.settings

import kotlinx.coroutines.flow.Flow

/** Who the owner said is not meant by a name in an old entry (#48). On the phone only: not in the database, not exported. */
interface OldNamesSettings {
    /** Empty when nothing is stored or readable. */
    val turnedDown: Flow<Set<NotThem>>

    suspend fun turnDown(names: Collection<NotThem>)

    suspend fun takeBack(names: Collection<NotThem>)
}

/**
 * In entry [entryId], the name is not [personId]. [entryCreatedAt] tells the entry from another with the same id, in a
 * journal that was restored from a different backup.
 */
data class NotThem(val entryId: Long, val entryCreatedAt: Long, val personId: Long)
