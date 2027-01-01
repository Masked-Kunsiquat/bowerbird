package com.closet.core.data.location

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.location.LocationListenerCompat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AndroidLocationProviderTest {
    private val manager = mockk<LocationManager>(relaxUnitFun = true)
    private val context = mockk<Context> { every { getSystemService(Context.LOCATION_SERVICE) } returns manager }
    private val provider = AndroidLocationProvider(context)

    @Before fun setUp() {
        mockkStatic(Looper::class)
        every { Looper.getMainLooper() } returns mockk()
        every { manager.isProviderEnabled(any<String>()) } returns true
        every { manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } returns null
        // What Android 11 and older answer to the approximate permission.
        every { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) } throws SecurityException("needs fine location")
    }

    @After fun tearDown() = unmockkStatic(Looper::class)

    private fun onRequest(answer: (LocationListener) -> Unit) =
        every { manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, any<LocationListener>(), any()) } answers { answer(arg(3)) }

    @Test fun `a refused GPS position still asks the network`() = runBlocking {
        val here = mockk<Location> {
            every { latitude } returns 52.0
            every { longitude } returns 5.0
        }
        onRequest {
            // The plain listener crashes before Android 11 when the provider's status changes.
            assertTrue(it is LocationListenerCompat)
            it.onLocationChanged(here)
        }
        assertEquals(52.0 to 5.0, provider.getLocation(1_000))
    }

    @Test fun `without the permission there is no position`() = runBlocking {
        onRequest { throw SecurityException("no permission") }
        assertNull(provider.getLocation(1_000))
    }
}
