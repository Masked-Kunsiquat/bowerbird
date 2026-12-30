package com.closet.features.chat.ai

import com.closet.core.data.ai.NanoAvailability
import com.closet.core.data.ai.ProviderNotConfiguredException
import com.closet.core.data.model.AiProvider
import com.closet.core.data.repository.AiPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class ChatAiProviderSelectorNanoTest {

    private val nano = mockk<OnDeviceChatProvider>()
    private val prefs = mockk<AiPreferencesRepository> { every { getAiEnabled() } returns flowOf(true) }
    private val selector = ChatAiProviderSelector(nano, mockk(), mockk(), mockk(), prefs)

    private suspend fun failureMessage(availability: NanoAvailability): String? {
        every { prefs.getSelectedProvider() } returns flowOf(AiProvider.Nano)
        every { prefs.getNanoAvailability() } returns flowOf(availability)
        val error = selector.current().exceptionOrNull()
        assertTrue(error is ProviderNotConfiguredException)
        return error?.message
    }

    @Test
    fun `ready returns the on-device provider`() = runTest {
        every { prefs.getSelectedProvider() } returns flowOf(AiProvider.Nano)
        every { prefs.getNanoAvailability() } returns flowOf(NanoAvailability.READY)
        assertSame(nano, selector.current().getOrThrow())
    }

    @Test
    fun `with AI switched off no provider is given, whichever is set up`() = runTest {
        every { prefs.getAiEnabled() } returns flowOf(false)
        every { prefs.getNanoAvailability() } returns flowOf(NanoAvailability.READY)
        every { prefs.getOpenAiApiKey() } returns flowOf("key")
        every { prefs.getAnthropicApiKey() } returns flowOf("key")
        every { prefs.getGeminiApiKey() } returns flowOf("key")
        for (provider in AiProvider.entries) {
            every { prefs.getSelectedProvider() } returns flowOf(provider)
            assertTrue(selector.current().exceptionOrNull() is AiSwitchedOffException, "$provider")
            assertNull(selector.providerLabel().first(), "$provider")
        }
    }

    @Test
    fun `not supported says the phone cannot run it`() = runTest {
        assertEquals(
            "On-device AI isn't supported on this phone. Choose another provider in Settings → AI.",
            failureMessage(NanoAvailability.NOT_SUPPORTED),
        )
    }

    @Test
    fun `downloading says to try again later`() = runTest {
        assertEquals(
            "The on-device model is still downloading. Try again in a few minutes, or open Settings → AI.",
            failureMessage(NanoAvailability.DOWNLOADING),
        )
    }

    @Test
    fun `failed says to check Settings`() = runTest {
        assertEquals(
            "On-device AI isn't ready. Open Settings → AI to check it.",
            failureMessage(NanoAvailability.FAILED),
        )
    }

    @Test
    fun `unknown says to check Settings`() = runTest {
        assertEquals(
            "On-device AI isn't ready. Open Settings → AI to check it.",
            failureMessage(NanoAvailability.UNKNOWN),
        )
    }
}
