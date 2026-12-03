package codes.yousef.summon.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.DataInputStream
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Exercises the default WebSocket transport against a real (minimal, RFC 6455) echo server. */
class WebSocketTransportJvmTest {
    private fun startEchoServer(): ServerSocket {
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            server.accept().use { socket ->
                val input = DataInputStream(socket.getInputStream())
                val output = socket.getOutputStream()
                val headers = generateSequence { readLine(input) }.takeWhile { it.isNotEmpty() }.toList()
                val key = headers.first { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }.substringAfter(':').trim()
                val accept = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
                )
                output.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
                output.flush()
                while (true) {
                    val first = input.read().takeIf { it >= 0 } ?: break
                    val second = input.read()
                    var length = (second and 0x7f).toLong()
                    if (length == 126L) length = input.readUnsignedShort().toLong() else if (length == 127L) length = input.readLong()
                    val mask = ByteArray(4).also(input::readFully)
                    val payload = ByteArray(length.toInt()).also(input::readFully)
                    payload.indices.forEach { payload[it] = (payload[it].toInt() xor mask[it % 4].toInt()).toByte() }
                    if (first and 0x0f == 0x8) break
                    val reply = "echo:${payload.decodeToString()}".toByteArray()
                    output.write(byteArrayOf(0x81.toByte(), reply.size.toByte()) + reply)
                    output.flush()
                }
            }
        }
        return server
    }

    private fun readLine(input: DataInputStream): String {
        val line = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) break
            if (c != '\r'.code) line.append(c.toChar())
        }
        return line.toString()
    }

    @Test
    fun sendWaitsForTheConnectionAndReceivesReplies() = runBlocking<Unit> {
        val server = startEchoServer()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val transport = WebSocketTransportFactory(scope).open("ws://127.0.0.1:${server.localPort}/signals")
        try {
            // Sent immediately after open(): must not be dropped while the handshake is in flight.
            withTimeout(10_000) {
                transport.send("hello")
                assertEquals("echo:hello", transport.incoming.first())
            }
        } finally {
            transport.close()
            scope.cancel()
            server.close()
        }
    }

    @Test
    fun sendFailsWhenTheConnectionCannotBeEstablished() = runBlocking<Unit> {
        val closedPort = ServerSocket(0).use { it.localPort }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val transport = WebSocketTransportFactory(scope).open("ws://127.0.0.1:$closedPort/signals")
        try {
            assertFailsWith<IllegalStateException> { withTimeout(10_000) { transport.send("hello") } }
        } finally {
            transport.close()
            scope.cancel()
        }
    }
}
