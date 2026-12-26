package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BridgeDatabase
import com.example.data.BridgeRepository
import com.example.data.DeviceProfile
import com.example.data.DeviceProfileStore
import com.example.hardware.DeviceHardwareController
import com.example.network.LocalWebPortalServer
import com.example.network.PeerBridgeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneBridgeRobolectricTest {

    @Test
    fun `phone normalization and pin generation work as expected`() {
        assertEquals("15552345678", DeviceProfileStore.normalizePhoneDigits("+1 (555) 234-5678"))
        val pin = DeviceProfileStore.generateSixDigitPin()
        assertEquals(6, pin.length)
        assertTrue(pin.all { it.isDigit() })
    }

    @Test
    fun `local web portal and peer client authenticate and sync clipboard and actions`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BridgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = BridgeRepository(context, db.bridgeDao())
        val hardware = DeviceHardwareController(context)
        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val freePort = ServerSocket(0).use { it.localPort }

        val profile = DeviceProfile(
            phoneNumber = "+1 555 234 5678",
            deviceName = "Test Pixel",
            pairingPin = "482910",
            serverPort = freePort,
        )

        val server = LocalWebPortalServer(
            repository = repo,
            hardware = hardware,
            profileProvider = { profile },
            scope = serverScope,
            onRemoteChange = {},
        )

        try {
            server.start(freePort)
            var waited = 0
            while (!server.isRunning.value && waited < 2000) {
                delay(50)
                waited += 50
            }
            assertTrue("Expected server to be running", server.isRunning.value)

            val client = PeerBridgeClient()
            val badPinResult = client.authenticateAndFetch(
                hostAddress = "127.0.0.1:$freePort",
                phoneNumber = "+15552345678",
                pin = "000000",
            )
            assertTrue(badPinResult.isFailure)

            val badPhoneResult = client.authenticateAndFetch(
                hostAddress = "127.0.0.1:$freePort",
                phoneNumber = "+19998887777",
                pin = "482910",
            )
            assertTrue(badPhoneResult.isFailure)

            val okAuth = client.authenticateAndFetch(
                hostAddress = "127.0.0.1:$freePort",
                phoneNumber = "555-234-5678",
                pin = "482910",
            )
            assertTrue(okAuth.isSuccess)
            assertEquals("Test Pixel", okAuth.getOrThrow().deviceName)

            val pushRes = client.pushClipboard(
                hostAddress = "127.0.0.1:$freePort",
                pin = "482910",
                content = "https://example.com/meeting",
                label = "Standup",
                sourceDevice = "Laptop",
            )
            assertTrue(pushRes.isSuccess)

            val actionRes = client.queueRemoteAction(
                hostAddress = "127.0.0.1:$freePort",
                pin = "482910",
                actionType = "SMS",
                target = "+15550001111",
                messageBody = "On my way",
                requestedBy = "Laptop",
            )
            assertTrue(actionRes.isSuccess)

            val refreshed = client.fetchState("127.0.0.1:$freePort", "482910").getOrThrow()
            assertEquals(1, refreshed.clipboardItems.size)
            assertTrue(refreshed.clipboardItems.first().isUrl)
            assertEquals(1, refreshed.pendingActions.size)
            assertEquals("SMS", refreshed.pendingActions.first().actionType)
            assertFalse(refreshed.telemetry.flashlightOn)
        } finally {
            server.stop()
            serverScope.cancel()
            hardware.release()
            db.close()
        }
    }
}
