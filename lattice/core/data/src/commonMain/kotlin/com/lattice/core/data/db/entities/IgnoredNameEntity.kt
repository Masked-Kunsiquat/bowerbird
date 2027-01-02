package com.lattice.core.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A word in the entries the owner said is not a person (#419), so it is not offered as one again. */
@Entity(tableName = "ignored_names")
data class IgnoredNameEntity(
    /** Lowercase: "Zoom" and "zoom" are one. */
    @PrimaryKey val key: String,
    /** As it was offered. */
    val name: String,
    @ColumnInfo(name = "ignored_at") val ignoredAt: Long,
)
