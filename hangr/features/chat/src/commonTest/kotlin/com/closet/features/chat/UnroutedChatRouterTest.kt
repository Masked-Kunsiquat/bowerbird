package com.closet.features.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/**
 * Smoke test for [UnroutedChatRouter].
 * It has no GMS dependencies and always returns [ChatRouter.RouterResult.Unrouted].
 */
class UnroutedChatRouterTest {

    @Test
    fun `Unrouted router always returns Unrouted regardless of input`() = runTest {
        val router = UnroutedChatRouter()
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route("anything"))
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route(""))
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route("how many items do I have?"))
        assertEquals(ChatRouter.RouterResult.Unrouted, router.route("what have i never worn"))
    }
}
