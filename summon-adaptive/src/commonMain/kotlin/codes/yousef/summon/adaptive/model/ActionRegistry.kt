package codes.yousef.summon.adaptive.model

/** Catalog of the semantic actions an application exposes to the adaptive engine. */
class ActionRegistry {
    private val actions = linkedMapOf<String, AdaptiveAction>()

    /** Registers [action]; ids must be unique. */
    fun register(action: AdaptiveAction) {
        require(action.id !in actions) { "Action '${action.id}' is already registered" }
        actions[action.id] = action
    }

    /** Registers every action in [actions]. */
    fun registerAll(vararg actions: AdaptiveAction) = actions.forEach(::register)

    /** The action registered under [id], or null. */
    operator fun get(id: String): AdaptiveAction? = actions[id]

    /** True if [id] is registered. */
    operator fun contains(id: String): Boolean = id in actions

    /** All registered descriptors, in registration order. */
    val descriptors: List<ActionDescriptor> get() = actions.values.map { it.descriptor }
}
