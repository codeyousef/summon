package codes.yousef.summon.passkeys

/** The JVM has no authenticator; flows report [PasskeyOutcome.Unsupported]. */
actual fun platformPasskeyClient(): PasskeyClient = object : PasskeyClient {
    override suspend fun isSupported(): Boolean = false
    override suspend fun isConditionalMediationAvailable(): Boolean = false
    override suspend fun create(optionsJson: String): String = throw PasskeyError.NotSupported()
    override suspend fun get(optionsJson: String, conditional: Boolean): String = throw PasskeyError.NotSupported()
}
