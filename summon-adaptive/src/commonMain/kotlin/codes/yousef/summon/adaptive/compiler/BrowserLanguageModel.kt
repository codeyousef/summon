package codes.yousef.summon.adaptive.compiler

/**
 * The browser's built-in language model (the Prompt API `LanguageModel`), or null where it does
 * not exist (the JVM). Availability is checked per call, so this is safe to include in a chain.
 */
expect fun browserLanguageModelBackend(): LanguageModelBackend?

/**
 * The default chain: browser built-in AI, then the optional remote endpoint, then the
 * deterministic fallback. End users never supply an API key.
 */
fun defaultMacroCompilers(remote: MacroCompiler? = null): List<MacroCompiler> = listOfNotNull(
    browserLanguageModelBackend()?.let { LanguageModelCompiler(it, name = "browser-ai") },
    remote,
    DeterministicCompiler()
)
