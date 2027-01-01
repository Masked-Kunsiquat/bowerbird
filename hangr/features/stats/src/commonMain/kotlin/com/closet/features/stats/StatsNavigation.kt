package com.closet.features.stats

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Top-level route for the Stats screen. */
@Serializable
object StatsRoute

/** Every priced and worn item, cheapest per wear first. [period] is a [StatPeriod]'s name. */
@Serializable
data class CostPerWearRoute(val period: String)

/** Every item that was never worn. */
@Serializable
object NeverWornRoute

/** Navigates to the Stats screen, applying [navOptions] for back-stack management. */
fun NavController.navigateToStats(navOptions: NavOptions? = null) {
    navigate(StatsRoute, navOptions)
}

/**
 * Registers [StatsRoute] and the pages its long lists open on, so that Stats itself stays short
 * however large the wardrobe is.
 *
 * @param navController Opens the two pages.
 * @param onBackFromCostPerWear Leaves [CostPerWearRoute].
 * @param onBackFromNeverWorn Leaves [NeverWornRoute].
 * @param onItemClick Called with an item ID when the user taps a clothing item in any list. The
 *   app module wires this to the item detail route.
 */
fun NavGraphBuilder.statsScreen(
    navController: NavController,
    onBackFromCostPerWear: () -> Unit,
    onBackFromNeverWorn: () -> Unit,
    onItemClick: (Long) -> Unit = {},
) {
    composable<StatsRoute> {
        StatsScreen(
            onItemClick = onItemClick,
            onShowCostPerWear = { period -> navController.navigate(CostPerWearRoute(period.name)) { launchSingleTop = true } },
            onShowNeverWorn = { navController.navigate(NeverWornRoute) { launchSingleTop = true } },
        )
    }
    composable<CostPerWearRoute> { entry ->
        val name = entry.toRoute<CostPerWearRoute>().period
        CostPerWearScreen(
            period = StatPeriod.entries.firstOrNull { it.name == name } ?: StatPeriod.ALL_TIME,
            onBack = onBackFromCostPerWear,
            onItemClick = onItemClick,
        )
    }
    composable<NeverWornRoute> {
        NeverWornScreen(onBack = onBackFromNeverWorn, onItemClick = onItemClick)
    }
}
