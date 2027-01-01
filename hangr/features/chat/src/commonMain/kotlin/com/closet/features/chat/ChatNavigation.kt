package com.closet.features.chat

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Top-level route for the Chat (Wardrobe Assistant) screen. */
@Serializable
object ChatRoute

/** Every piece an answer is about. [title] is what they have in common, or null. */
@Serializable
data class ChatPiecesRoute(val title: String?, val ids: List<Long>)

/** Navigates to the Chat screen, applying [navOptions] for back-stack management. */
fun NavController.navigateToChat(navOptions: NavOptions? = null) {
    navigate(ChatRoute, navOptions)
}

/**
 * Registers [ChatRoute] and the page its long answers open on.
 *
 * @param navController Opens that page.
 * @param onBackFromPieces Leaves [ChatPiecesRoute].
 * @param onNavigateToItem Called with an item ID when the user taps a piece.
 * @param onNavigateToRecommendations Called when the user taps "See other outfits".
 * @param onNavigateToLog Called with item IDs when the user taps "Save outfit". Null (the default) leaves the button out.
 */
fun NavGraphBuilder.chatScreen(
    navController: NavController,
    onBackFromPieces: () -> Unit,
    onNavigateToItem: (Long) -> Unit = {},
    onNavigateToRecommendations: () -> Unit = {},
    onNavigateToLog: ((List<Long>) -> Unit)? = null,
) {
    composable<ChatRoute> {
        ChatScreen(
            onNavigateToItem = onNavigateToItem,
            onNavigateToRecommendations = onNavigateToRecommendations,
            onNavigateToLog = onNavigateToLog,
            onShowPieces = { title, ids -> navController.navigate(ChatPiecesRoute(title, ids)) { launchSingleTop = true } },
        )
    }
    composable<ChatPiecesRoute> { entry ->
        val route = entry.toRoute<ChatPiecesRoute>()
        ChatPiecesScreen(route.title, route.ids, onBack = onBackFromPieces, onOpenPiece = onNavigateToItem)
    }
}
