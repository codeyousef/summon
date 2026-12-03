package codes.yousef.summon.network

import codes.yousef.summon.effects.WebSocketConfig
import codes.yousef.summon.effects.WebSocketEvent
import codes.yousef.summon.effects.createWebSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * A bidirectional message channel (WebSocket, server-sent events, a custom protocol, …).
 */
interface MessageTransport : AutoCloseable {
    /** Messages received from the peer. */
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
        val messages = MutableSharedFlow<String>(
            extraBufferCapacity = config.maxQueuedEvents,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        val socket = createWebSocket(config, scope)
        socket.onEvent { event -> if (event is WebSocketEvent.Message) messages.tryEmit(event.data) }
        socket.connect(config.url, config.protocols)
        return object : MessageTransport {
            override val incoming: Flow<String> = messages.asSharedFlow()
            override suspend fun send(message: String) = socket.send(message)
            override fun close() = socket.dispose()
        }
    }
}
