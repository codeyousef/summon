package codes.yousef.summon.adaptive.compiler

import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.adaptive.model.MacroViolation
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What a user asked to turn into a shortcut. */
@Serializable
sealed interface CompileRequest {
    /** Slot the resulting button belongs to. */
    val slotId: String

    /** Save a detected routine; steps carry the parameters last used. */
    @Serializable
    @SerialName("routine")
    data class FromRoutine(
        /** Recorded steps, kept verbatim. */
        val steps: List<MacroStep>,
        override val slotId: String
    ) : CompileRequest

    /** A single-line natural-language request from the command bar. */
    @Serializable
    @SerialName("text")
    data class FromText(
        /** The user's request. */
        val text: String,
        override val slotId: String
    ) : CompileRequest {
        init {
            require(text.isNotBlank() && text.length <= MAX_REQUEST_LENGTH) { "Requests must be 1 to $MAX_REQUEST_LENGTH characters" }
        }
    }

    /** Request limits. */
    companion object {
        /** Longest accepted request text. */
        const val MAX_REQUEST_LENGTH: Int = 280
    }
}

/**
 * A compiler's proposed macro before it is assigned an id and validated.
 *
 * @property label Proposed button label.
 * @property steps Proposed steps.
 */
@Serializable
data class MacroDraft(val label: String, val steps: List<MacroStep>)

/** What a single compiler produced. Also the wire format of the remote compiler endpoint. */
@Serializable
sealed interface CompileResult {
    /** The request maps onto registered actions. */
    @Serializable
    @SerialName("compiled")
    data class Compiled(
        /** The proposed macro. */
        val draft: MacroDraft
    ) : CompileResult

    /** The request needs something the catalog does not offer. */
    @Serializable
    @SerialName("unsupported")
    data class Unsupported(
        /** Reason shown to the user. */
        val userMessage: String,
        /** Missing integration, when identifiable. */
        val missingCapability: String? = null
    ) : CompileResult

    /** This compiler could not produce an answer; the chain tries the next one. */
    @Serializable
    @SerialName("failed")
    data class Failed(
        /** Diagnostic reason. */
        val reason: String
    ) : CompileResult
}

/**
 * A request the application could not fulfil, for the developer's product backlog.
 *
 * @property text What the user asked for.
 * @property slotId Where they asked.
 * @property userMessage The reason shown to the user.
 * @property missingCapability Integration or capability the compiler identified as missing.
 * @property timestampMillis When it was requested.
 */
@Serializable
data class FeatureRequestEvent(
    val text: String,
    val slotId: String,
    val userMessage: String,
    val missingCapability: String?,
    val timestampMillis: Long
)

/** Final outcome of a [CompilerChain] run. */
sealed interface CompileOutcome {
    /** A validated macro, ready to save. */
    data class Compiled(
        /** The validated macro. */
        val macro: MacroSpec,
        /** Name of the compiler that produced it. */
        val compiler: String
    ) : CompileOutcome

    /** Outside the catalog; [event] was emitted for the backlog. */
    data class Unsupported(
        /** Reason shown to the user. */
        val userMessage: String,
        /** The emitted backlog event. */
        val event: FeatureRequestEvent
    ) : CompileOutcome

    /** No compiler produced a valid macro. */
    data class Failed(
        /** Why each compiler failed. */
        val reasons: List<String>,
        /** Violations of the last rejected draft. */
        val violations: List<MacroViolation> = emptyList()
    ) : CompileOutcome
}
