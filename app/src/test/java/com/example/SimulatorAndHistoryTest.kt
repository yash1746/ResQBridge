package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IncidentEntity
import com.example.data.local.ResQDatabase
import com.example.data.sensors.SimulatedSensorPacket
import com.example.data.sensors.SimulatorWebSocketServer
import com.example.data.sensors.WebSocketStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SimulatorAndHistoryTest {

    private lateinit var context: Context
    private lateinit var db: ResQDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ResQDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun fakeIncident(id: String, userId: String = "USR-1", ts: Long = 1_000L) = IncidentEntity(
        incidentId = id,
        userId = userId,
        detectedAtMs = ts,
        queuedAtMs = ts,
        source = "AUTO_RULE_ENGINE",
        isTestEvent = false,
        estimatedSeverity = "HIGH",
        severityRationale = "Test",
        ruleEvidenceRatio = 0.66,
        triggeredConditionsSummary = "Test",
        locationSummary = "Unknown",
        sensorSummary = "Accel 4.0 g",
        vehicleSummary = "Unknown",
        emergencyContactSummary = "Unknown",
        deviceConnectivitySummary = "Test",
        confirmationStatus = "NEEDS_HELP",
        userNotes = "",
        hazardInfo = "Unknown",
        syncStatus = "LOCAL_ONLY_PENDING_SYNC",
        responseStatus = "QUEUED_LOCAL",
        fullPacketJson = "{}"
    )

    @Test
    fun deleteIndividualAndDeleteAllIncidentsWork() = runBlocking {
        val dao = db.incidentDao()
        dao.insertIfAbsent(fakeIncident("INC-1", ts = 1_000L))
        dao.insertIfAbsent(fakeIncident("INC-2", ts = 2_000L))
        dao.insertIfAbsent(fakeIncident("INC-3", userId = "USR-OTHER", ts = 3_000L))

        dao.deleteById("INC-1", "USR-1")
        val remaining = dao.observeForUser("USR-1").first()
        assertEquals(listOf("INC-2"), remaining.map { it.incidentId })

        dao.deleteAllForUser("USR-1")
        assertTrue(dao.observeForUser("USR-1").first().isEmpty())
        // Other user's records remain untouched
        assertEquals(1, dao.observeForUser("USR-OTHER").first().size)
    }

    @Test
    fun parseSimulatorPayloadSupportsFlatAndNestedAndRejectsInvalid() {
        val flat = SimulatorWebSocketServer.parseSimulatorPayload(
            """{"ax":12.5,"ay":-2.0,"az":38.0,"gx":1.5,"gy":2.5,"gz":3.0,"speed_kmh":55.5}"""
        )
        assertNotNull(flat?.accel)
        assertEquals(38.0f, flat?.accel?.zMs2 ?: 0f, 0.01f)
        assertEquals(55.5, flat?.gps?.speedKmh ?: 0.0, 0.01)

        val nested = SimulatorWebSocketServer.parseSimulatorPayload(
            """{"accel":{"x":1,"y":2,"z":9.8},"gyro":{"x":0.1,"y":0.2,"z":0.3}}"""
        )
        assertNotNull(nested?.accel)
        assertNotNull(nested?.gyro)
        assertNull(nested?.gps)

        assertNull(SimulatorWebSocketServer.parseSimulatorPayload("not-json"))
        assertNull(SimulatorWebSocketServer.parseSimulatorPayload("""{"foo":"bar"}"""))
    }

    @Test
    fun webSocketServerCompletesHandshakeAndReceivesMaskedJsonFrame() {
        val listeningLatch = CountDownLatch(1)
        val connectedLatch = CountDownLatch(1)
        val packetLatch = CountDownLatch(1)
        val boundPort = AtomicInteger(0)
        var receivedPacket: SimulatedSensorPacket? = null

        val server = SimulatorWebSocketServer(
            onStateChanged = { state ->
                if (state.status == WebSocketStatus.LISTENING && state.port > 0) {
                    boundPort.set(state.port)
                    listeningLatch.countDown()
                }
                if (state.status == WebSocketStatus.CONNECTED) {
                    connectedLatch.countDown()
                }
            },
            onPacketReceived = { packet ->
                receivedPacket = packet
                packetLatch.countDown()
            }
        )

        try {
            server.start(preferredPort = 0)
            assertTrue("Server did not start listening", listeningLatch.await(3, TimeUnit.SECONDS))

            Socket("127.0.0.1", boundPort.get()).use { client ->
                val out = client.getOutputStream()
                val input = BufferedInputStream(client.getInputStream())
                val handshake = buildString {
                    append("GET /sensor HTTP/1.1\r\n")
                    append("Host: 127.0.0.1:${boundPort.get()}\r\n")
                    append("Upgrade: websocket\r\n")
                    append("Connection: Upgrade\r\n")
                    append("Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n")
                    append("Sec-WebSocket-Version: 13\r\n\r\n")
                }
                out.write(handshake.toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                // Read HTTP 101 response headers
                val headerBuf = StringBuilder()
                while (!headerBuf.endsWith("\r\n\r\n")) {
                    val b = input.read()
                    assertTrue(b != -1)
                    headerBuf.append(b.toChar())
                }
                assertTrue(headerBuf.contains("101 Switching Protocols"))
                assertTrue(headerBuf.contains("s3pPLMBiTxaQ9kYGzzhZRbK+xOo="))
                assertTrue("Server did not report CONNECTED", connectedLatch.await(2, TimeUnit.SECONDS))

                // Send masked RFC 6455 text frame
                val jsonBytes = """{"ax":0,"ay":0,"az":45.0,"gx":4.0,"gy":0,"gz":0,"speed_kmh":20}"""
                    .toByteArray(StandardCharsets.UTF_8)
                val mask = byteArrayOf(0x12, 0x34, 0x56, 0x78)
                out.write(0x81) // FIN + text opcode
                out.write(0x80 or jsonBytes.size) // Masked + 7-bit length
                out.write(mask)
                for (i in jsonBytes.indices) {
                    out.write(jsonBytes[i].toInt() xor mask[i % 4].toInt())
                }
                out.flush()

                assertTrue("Server did not receive packet", packetLatch.await(2, TimeUnit.SECONDS))
                assertEquals(45.0f, receivedPacket?.accel?.zMs2 ?: 0f, 0.01f)
                assertEquals(4.0f, receivedPacket?.gyro?.xRadSec ?: 0f, 0.01f)
                assertEquals(20.0, receivedPacket?.gps?.speedKmh ?: 0.0, 0.01)
            }
        } finally {
            server.stop()
        }
    }
}
