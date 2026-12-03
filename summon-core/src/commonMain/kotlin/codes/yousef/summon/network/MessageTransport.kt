package codes.yousef.summon.network

import codes.yousef.summon.effects.WebSocketConfig
import codes.yousef.summon.effects.WebSocketErrorCode
import codes.yousef.summon.effects.WebSocketEvent
import codes.yousef.summon.effects.createWebSocket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * A bidirectional message channel (WebSocket, server-sent events, a custom protocol, …).
 */
interface MessageTransport : AutoCloseable {
    /** Messages received from the peer, buffered until collected; each message is delivered once. */
    val incoming: Flow<String>

    /** Sends [message] to the peer. */
    suspend fun send(message: String)
}

/** Opens [MessageTransport]s; inject a custom factory to change the protocol. */
fun interface MessageTransportFactory {
    /** Opens a transport to [url]. */
    fun open(url: String): MessageTransport
}

/**
 * Default factory backed by Summon's bounded [createWebSocket] client.
 *
 * @param scope Scope that owns connection lifecycles.
 * @param configure Adjusts the WebSocket configuration for each URL.
 */
class WebSocketTransportFactory(
    private val scope: CoroutineScope,
    private val configure: (WebSocketConfig) -> WebSocketConfig = { it }
) : MessageTransportFactory {
    override fun open(url: String): MessageTransport {
        val config = configure(WebSocketConfig(url))
        // Buffered so replies that arrive before the consumer starts collecting are not lost.
        val messages = Channel<String>(capacity = config.maxQueuedEvents, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        val connected = CompletableDeferred<Unit>()
        val socket = createWebSocket(config, scope)
        socket.onEvent { event ->
            when (event) {
                is WebSocketEvent.Message -> messages.trySend(event.data)
                WebSocketEvent.Connected -> connected.complete(Unit)
                is WebSocketEvent.Error ->
                    if (event.code == WebSocketErrorCode.CONNECTION) {
                        connected.completeExceptionally(IllegalStateException("WebSocket connection to $url failed"))
                    }
                else -> Unit
            }
        }
        // createWebSocket connects immediately; calling connect() again would replace that socket.
        return object : MessageTransport {
            override val incoming: Flow<String> = messages.receiveAsFlow()

            /** Waits for the connection, then sends; fails if the connection cannot be established. */
            override suspend fun send(message: String) {
                connected.await()
                socket.send(message)
            }

            override fun close() {
                socket.dispose()
                messages.close()
            }
        }
    }
}
