package com.lattice.core.ui.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute

/**
 * Closes the screen [T], and only that one. A second quick tap on its Back arrow finds another screen on top and does
 * nothing; a plain `popBackStack()` would close that one too, down to an empty app.
 */
inline fun <reified T : Any> NavController.leave() {
    if (currentBackStackEntry?.destination?.hasRoute<T>() == true) popBackStack()
}
