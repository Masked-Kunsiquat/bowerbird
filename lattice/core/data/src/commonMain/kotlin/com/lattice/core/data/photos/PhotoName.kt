package com.lattice.core.data.photos

private val UUID_NAME = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/**
 * Whether [name] is one the app gives a stored photo: a random UUID, never a path. Everything that
 * reads a name from outside (a backup) or touches a file by name asks this.
 */
internal fun isPhotoName(name: String): Boolean = UUID_NAME.matches(name)
