package com.example.data.sensors

import com.example.domain.model.GpsReading
import com.example.domain.model.RawAccelSample
import com.example.domain.model.RawGyroSample
import com.example.domain.model.SensorAvailability
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class WebSocketStatus(val label: String) {
    STOPPED("Stopped"),
    LISTENING("Listening"),
    CONNECTED("Connected"),
    ERROR("Error")
}

data class WebSocketServerState(
    val status: WebSocketStatus = WebSocketStatus.STOPPED,
    val endpointUrl: String = "",
    val port: Int = SimulatorWebSocketServer.DEFAULT_PORT,
    val connectedClients: Int = 0,
    val packetsReceived: Long = 0L,
    val lastPacketMs: Long = 0L,
    val lastError: String? = null
)

data class SimulatedSensorPacket(
    val accel: RawAccelSample?,
    val gyro: RawGyroSample?,
    val gps: GpsReading?,
    val timestampMs: Long
)

/**
 * Lightweight embedded RFC 6455 WebSocket server for simulator sensor streaming.
 * Uses pure Kotlin + Java standard library sockets with zero third-party networking dependencies.
 */
class SimulatorWebSocketServer(
    private val onStateChanged: (WebSocketServerState) -> Unit,
    private val onPacketReceived: (SimulatedSensorPacket) -> Unit
) {
    companion object {
        const val DEFAULT_PORT = 8765
        const val ENDPOINT_PATH = "/sensor"
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val MAX_HEADER_BYTES = 8 * 1024
        private const val MAX_FRAME_BYTES = 64 * 1024

        const val SAMPLE_JSON_PAYLOAD =
            """{"ax":0.2,"ay":-0.1,"az":9.81,"gx":0.02,"gy":0.01,"gz":0.0,"speed_kmh":45}"""

        fun resolveLocalIpv4Address(): String {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
                val candidates = mutableListOf<Pair<Int, String>>()
                for (iface in Collections.list(interfaces)) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.orEmpty().lowercase()
                    val priority = when {
                        name.startsWith("wlan") -> 1
                        name.startsWith("ap") || name.startsWith("swlan") -> 2
                        name.startsWith("rndis") || name.startsWith("eth") -> 3
                        else -> 4
                    }
                    for (addr in Collections.list(iface.inetAddresses)) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            addr.hostAddress?.let { ip -> candidates.add(priority to ip) }
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
            }.getOrDefault("127.0.0.1")
        }

        fun buildEndpointUrl(port: Int = DEFAULT_PORT): String {
            val host = resolveLocalIpv4Address()
            return "ws://$host:$port$ENDPOINT_PATH"
        }

        fun parseSimulatorPayload(jsonText: String, fallbackNowMs: Long = System.currentTimeMillis()): SimulatedSensorPacket? {
            return runCatching {
                val root = JSONObject(jsonText.trim())
                val ts = optFiniteDouble(root, "timestamp_ms", "timestamp")?.toLong()
                    ?.takeIf { it > 0L } ?: fallbackNowMs

                // Accelerometer: supports nested accel/accelerometer object or flat ax/ay/az, accel_x/y/z
                val accelObj = root.optJSONObject("accel") ?: root.optJSONObject("accelerometer")
                val ax = if (accelObj != null) {
                    optFiniteDouble(accelObj, "x", "ax")
                } else {
                    optFiniteDouble(root, "ax", "accel_x", "accelX")
                }
                val ay = if (accelObj != null) {
                    optFiniteDouble(accelObj, "y", "ay")
                } else {
                    optFiniteDouble(root, "ay", "accel_y", "accelY")
                }
                val az = if (accelObj != null) {
                    optFiniteDouble(accelObj, "z", "az")
                } else {
                    optFiniteDouble(root, "az", "accel_z", "accelZ")
                }
                val accel = if (ax != null && ay != null && az != null) {
                    RawAccelSample(ax.toFloat(), ay.toFloat(), az.toFloat(), ts)
                } else {
                    null
                }

                // Gyroscope: supports nested gyro/gyroscope object or flat gx/gy/gz, gyro_x/y/z
                val gyroObj = root.optJSONObject("gyro") ?: root.optJSONObject("gyroscope")
                val gx = if (gyroObj != null) {
                    optFiniteDouble(gyroObj, "x", "gx")
                } else {
                    optFiniteDouble(root, "gx", "gyro_x", "gyroX")
                }
                val gy = if (gyroObj != null) {
                    optFiniteDouble(gyroObj, "y", "gy")
                } else {
                    optFiniteDouble(root, "gy", "gyro_y", "gyroY")
                }
                val gz = if (gyroObj != null) {
                    optFiniteDouble(gyroObj, "z", "gz")
                } else {
                    optFiniteDouble(root, "gz", "gyro_z", "gyroZ")
                }
                val gyro = if (gx != null && gy != null && gz != null) {
                    RawGyroSample(gx.toFloat(), gy.toFloat(), gz.toFloat(), ts)
                } else {
                    null
                }

                // Optional GPS: supports nested gps/location object or flat lat/lon/speed_kmh/accuracy
                val gpsObj = root.optJSONObject("gps") ?: root.optJSONObject("location")
                val lat = if (gpsObj != null) {
                    optFiniteDouble(gpsObj, "lat", "latitude")
                } else {
                    optFiniteDouble(root, "lat", "latitude")
                }
                val lon = if (gpsObj != null) {
                    optFiniteDouble(gpsObj, "lon", "lng", "longitude")
                } else {
                    optFiniteDouble(root, "lon", "lng", "longitude")
                }
                val speedKmh = if (gpsObj != null) {
                    optFiniteDouble(gpsObj, "speed_kmh", "speedKmh", "speed")
                } else {
                    optFiniteDouble(root, "speed_kmh", "speedKmh", "speed")
                }
                val accuracy = if (gpsObj != null) {
                    optFiniteDouble(gpsObj, "accuracy", "accuracy_meters")
                } else {
                    optFiniteDouble(root, "accuracy", "accuracy_meters")
                }
                val gps = if (lat != null && lon != null || speedKmh != null) {
                    GpsReading(
                        latitude = lat ?: 0.0,
                        longitude = lon ?: 0.0,
                        speedKmh = speedKmh?.coerceAtLeast(0.0),
                        accuracyMeters = accuracy?.toFloat()?.coerceAtLeast(0f) ?: 5f,
                        timestampMs = ts,
                        availability = SensorAvailability.AVAILABLE
                    )
                } else {
                    null
                }

                if (accel == null && gyro == null && gps == null) {
                    null
                } else {
                    SimulatedSensorPacket(accel = accel, gyro = gyro, gps = gps, timestampMs = ts)
                }
            }.getOrNull()
        }

        private fun optFiniteDouble(obj: JSONObject, vararg keys: String): Double? {
            for (key in keys) {
                if (obj.has(key) && !obj.isNull(key)) {
                    val value = obj.optDouble(key, Double.NaN)
                    if (value.isFinite()) return value
                }
            }
            return null
        }
    }

    private val running = AtomicBoolean(false)
    private val clientCount = AtomicInteger(0)
    private val packetCount = AtomicLong(0L)
    private val lastPacketMs = AtomicLong(0L)
    private val activeSockets = Collections.synchronizedSet(mutableSetOf<Socket>())

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var acceptThread: Thread? = null
    @Volatile
    private var boundPort: Int = DEFAULT_PORT
    @Volatile
    private var currentUrl: String = ""

    fun start(preferredPort: Int = DEFAULT_PORT) {
        if (!running.compareAndSet(false, true)) return

        packetCount.set(0L)
        lastPacketMs.set(0L)
        clientCount.set(0)

        acceptThread = Thread {
            try {
                val ss = openServerSocket(preferredPort)
                serverSocket = ss
                boundPort = ss.localPort
                currentUrl = buildEndpointUrl(boundPort)
                emitState(status = WebSocketStatus.LISTENING, error = null)

                while (running.get()) {
                    val socket = try {
                        ss.accept()
                    } catch (_: SocketException) {
                        break
                    }
                    activeSockets.add(socket)
                    Thread({ handleClient(socket) }, "ResQ-WS-Client-${socket.port}").apply {
                        isDaemon = true
                        start()
                    }
                }
            } catch (e: Exception) {
                if (running.get()) {
                    running.set(false)
                    emitState(
                        status = WebSocketStatus.ERROR,
                        error = e.message ?: "Failed to start WebSocket server"
                    )
                }
            } finally {
                closeAllSockets()
                if (!running.get()) {
                    emitState(status = WebSocketStatus.STOPPED, error = null)
                }
            }
        }.apply {
            name = "ResQ-WS-Server"
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        closeAllSockets()
        acceptThread?.interrupt()
        acceptThread = null
        clientCount.set(0)
        emitState(status = WebSocketStatus.STOPPED, error = null)
    }

    private fun openServerSocket(preferredPort: Int): ServerSocket {
        return try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(preferredPort))
            }
        } catch (_: Exception) {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }
    }

    private fun handleClient(socket: Socket) {
        var counted = false
        try {
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            val wsKey = performHandshake(input, output)
            if (wsKey == null) {
                socket.close()
                return
            }

            counted = true
            clientCount.incrementAndGet()
            emitState(status = WebSocketStatus.CONNECTED, error = null)

            sendTextFrame(
                output,
                """{"status":"connected","mode":"simulator","endpoint":"$currentUrl","sample":$SAMPLE_JSON_PAYLOAD}"""
            )

            val messageBuffer = ByteArrayOutputStream()
            var isTextMessage = false

            while (running.get() && !socket.isClosed) {
                val frame = readFrame(input) ?: break
                when (frame.opcode) {
                    0x8 -> { // Close frame
                        runCatching { sendControlFrame(output, 0x8, ByteArray(0)) }
                        break
                    }
                    0x9 -> { // Ping -> respond with Pong
                        runCatching { sendControlFrame(output, 0xA, frame.payload) }
                    }
                    0xA -> Unit // Pong
                    0x1 -> { // Text frame
                        messageBuffer.reset()
                        messageBuffer.write(frame.payload)
                        isTextMessage = true
                        if (frame.fin) {
                            processTextPayload(messageBuffer.toString(StandardCharsets.UTF_8.name()))
                            messageBuffer.reset()
                            isTextMessage = false
                        }
                    }
                    0x0 -> { // Continuation frame
                        if (isTextMessage) {
                            if (messageBuffer.size() + frame.payload.size <= MAX_FRAME_BYTES) {
                                messageBuffer.write(frame.payload)
                                if (frame.fin) {
                                    processTextPayload(messageBuffer.toString(StandardCharsets.UTF_8.name()))
                                    messageBuffer.reset()
                                    isTextMessage = false
                                }
                            } else {
                                messageBuffer.reset()
                                isTextMessage = false
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Client disconnected or sent invalid frame; return server cleanly to listening state
        } finally {
            activeSockets.remove(socket)
            runCatching { socket.close() }
            if (counted) {
                val remaining = clientCount.decrementAndGet().coerceAtLeast(0)
                if (running.get()) {
                    emitState(
                        status = if (remaining > 0) WebSocketStatus.CONNECTED else WebSocketStatus.LISTENING,
                        error = null
                    )
                }
            }
        }
    }

    private fun processTextPayload(text: String) {
        val packet = parseSimulatorPayload(text)
        if (packet != null) {
            packetCount.incrementAndGet()
            lastPacketMs.set(System.currentTimeMillis())
            onPacketReceived(packet)
            emitState(
                status = if (clientCount.get() > 0) WebSocketStatus.CONNECTED else WebSocketStatus.LISTENING,
                error = null
            )
        } else {
            emitState(
                status = if (clientCount.get() > 0) WebSocketStatus.CONNECTED else WebSocketStatus.LISTENING,
                error = "Ignored invalid JSON packet"
            )
        }
    }

    private fun performHandshake(input: InputStream, output: OutputStream): String? {
        val headerBytes = ByteArrayOutputStream()
        var state = 0
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> break
                b == '\r'.code -> 1
                else -> 0
            }
        }
        val headerText = headerBytes.toString(StandardCharsets.US_ASCII.name())
        var wsKey: String? = null
        headerText.split("\r\n").forEach { line ->
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim()
                val value = line.substring(colon + 1).trim()
                if (key.equals("Sec-WebSocket-Key", ignoreCase = true)) {
                    wsKey = value
                }
            }
        }
        val clientKey = wsKey ?: return null
        val acceptBytes = MessageDigest.getInstance("SHA-1")
            .digest((clientKey + WS_GUID).toByteArray(StandardCharsets.US_ASCII))
        val acceptValue = Base64.getEncoder().encodeToString(acceptBytes)

        val response = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: ").append(acceptValue).append("\r\n")
            append("\r\n")
        }
        synchronized(output) {
            output.write(response.toByteArray(StandardCharsets.US_ASCII))
            output.flush()
        }
        return clientKey
    }

    private data class WsFrame(val fin: Boolean, val opcode: Int, val payload: ByteArray)

    private fun readFrame(input: InputStream): WsFrame? {
        val b0 = input.read()
        if (b0 == -1) return null
        val b1 = input.read()
        if (b1 == -1) return null

        val fin = (b0 and 0x80) != 0
        val opcode = b0 and 0x0F
        val masked = (b1 and 0x80) != 0
        var length = (b1 and 0x7F).toLong()

        if (length == 126L) {
            val ext = readExactly(input, 2)
            length = (((ext[0].toInt() and 0xFF) shl 8) or (ext[1].toInt() and 0xFF)).toLong()
        } else if (length == 127L) {
            val ext = readExactly(input, 8)
            length = 0L
            for (i in 0 until 8) {
                length = (length shl 8) or (ext[i].toLong() and 0xFFL)
            }
        }

        if (length < 0 || length > MAX_FRAME_BYTES) return null

        val maskKey = if (masked) readExactly(input, 4) else null
        val payload = readExactly(input, length.toInt())
        if (maskKey != null) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
            }
        }
        return WsFrame(fin = fin, opcode = opcode, payload = payload)
    }

    private fun readExactly(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(buf, offset, count - offset)
            if (read == -1) throw EOFException("Unexpected end of WebSocket stream")
            offset += read
        }
        return buf
    }

    private fun sendTextFrame(output: OutputStream, text: String) {
        sendControlFrame(output, 0x1, text.toByteArray(StandardCharsets.UTF_8))
    }

    private fun sendControlFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        synchronized(output) {
            output.write(0x80 or (opcode and 0x0F))
            when {
                payload.size < 126 -> output.write(payload.size)
                payload.size <= 65535 -> {
                    output.write(126)
                    output.write((payload.size shr 8) and 0xFF)
                    output.write(payload.size and 0xFF)
                }
                else -> {
                    output.write(127)
                    val len = payload.size.toLong()
                    for (shift in 56 downTo 0 step 8) {
                        output.write(((len shr shift) and 0xFFL).toInt())
                    }
                }
            }
            if (payload.isNotEmpty()) {
                output.write(payload)
            }
            output.flush()
        }
    }

    private fun closeAllSockets() {
        val snapshot = synchronized(activeSockets) { activeSockets.toList() }
        snapshot.forEach { runCatching { it.close() } }
        activeSockets.clear()
    }

    private fun emitState(status: WebSocketStatus, error: String?) {
        onStateChanged(
            WebSocketServerState(
                status = status,
                endpointUrl = if (currentUrl.isNotBlank()) currentUrl else buildEndpointUrl(boundPort),
                port = boundPort,
                connectedClients = clientCount.get(),
                packetsReceived = packetCount.get(),
                lastPacketMs = lastPacketMs.get(),
                lastError = error
            )
        )
    }
}
