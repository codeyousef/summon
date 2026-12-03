package codes.yousef.summon.query

/** Source of the environment events that trigger query revalidation. */
fun interface RevalidationSignals {
    /**
     * Subscribes to window-focus and network-reconnect events.
     *
     * @return A function that removes the subscription.
     */
    fun subscribe(onFocus: () -> Unit, onReconnect: () -> Unit): () -> Unit

    /** Built-in signal sources. */
    companion object {
        /** Emits nothing; used on the server and in tests. */
        val None: RevalidationSignals = RevalidationSignals { _, _ -> {} }
    }
}

/** Browser focus/online events on web targets, [RevalidationSignals.None] on the JVM. */
expect fun platformRevalidationSignals(): RevalidationSignals
