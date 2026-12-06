package codes.yousef.summon.routing


import codes.yousef.summon.components.display.Text
import codes.yousef.summon.modifier.*
import codes.yousef.summon.runtime.Composable
import codes.yousef.summon.runtime.CompositionLocal

// --- Expected Router Interface ---

/**
 * Expected interface for the Router.
 * Platform implementations (JVM, JS) will provide the actual class.
 */
expect interface Router {
    /**
     * Navigates to the specified path.
     * Platform implementations handle history updates (e.g., browser pushState).
     */
    fun navigate(path: String, pushState: Boolean = true)

    /**
     * Composes the UI for the router at the given initial path.
     * This might be specific to certain platform renderers.
     */
    @Composable
    fun create(initialPath: String)

    /**
     * The current path of the router.
     * This helps components like NavLink determine their active state.
     */
    val currentPath: String
}

// --- Router Definition and Matching (Defined ONCE) ---

/**
 * Represents route definition.
 *
 * @property path Target path.
 * @property content Composable content emitted by this API.
 * @property title The title value.
 * @property description The description value.
 * @property canonicalUrl The canonical url value.
 * @property guards The guards value.
 */
data class RouteDefinition(
    val path: String,
    val content: @Composable (RouteParams) -> Unit,
    val title: String? = null,
    val description: String? = null,
    val canonicalUrl: String? = null,
    val guards: List<RouteGuard> = emptyList()
)

/**
 * Container for route parameters extracted from the URL path.

 * @property params The params value.
 */
data class RouteParams(val params: Map<String, String>) {
    /**
     * Query-string parameters of the current route (empty unless the router calls
     * `acceptQueryParameters()`). Kept out of the primary constructor for binary compatibility, so
     * it is not part of `equals`, `hashCode`, or `copy`.
     */
    var query: QueryParameters = QueryParameters.Empty
        private set

    /** Path parameters plus the route's query parameters. */
    constructor(params: Map<String, String>, query: QueryParameters) : this(params) {
        this.query = query
    }

    /** Provides route params factory and constant members. */
    companion object {
        /**
         * Gets the current route parameters.
         */
        val current: RouteParams
            @Composable
            get() = LocalRouteParams.current ?: RouteParams(emptyMap())
    }

    /**
     * Gets a parameter value or null if not found.
     */
    operator fun get(key: String): String? = params[key]

    /**
     * Gets a parameter value or a default value if not found.
     */
    fun getOrDefault(key: String, defaultValue: String): String = params[key] ?: defaultValue

    /**
     * Returns the entire params map.
     */
    fun asMap(): Map<String, String> = params

    /**
     * Converts a parameter to Int or returns null if not found or not a valid Int.
     */
    fun getInt(key: String): Int? = params[key]?.toIntOrNull()

    /**
     * Converts a parameter to Long or returns null if not found or not a valid Long.
     */
    fun getLong(key: String): Long? = params[key]?.toLongOrNull()

    /**
     * Converts a parameter to Boolean or returns null if not found or not a valid Boolean.
     */
    fun getBoolean(key: String): Boolean? = params[key]?.let {
        when (it.lowercase()) {
            "true" -> true
            "false" -> false
            else -> null // Return null for other strings
        }
    }

    /**
     * Converts a parameter to Float or returns null if not found or not a valid Float.
     */
    fun getFloat(key: String): Float? = params[key]?.toFloatOrNull()

    /**
     * Converts a parameter to Double or returns null if not found or not a valid Double.
     */
    fun getDouble(key: String): Double? = params[key]?.toDoubleOrNull()
}

// CompositionLocal for RouteParams
private val localRouteParams = CompositionLocal.compositionLocalOf<RouteParams?>(null)

/**
 * Access to the current route parameters.
 */
val LocalRouteParams = localRouteParams

/**
 * Represents route match result.
 *
 * @property route The route value.
 * @property params The params value.
 */
data class RouteMatchResult(
    val route: RouteDefinition,
    val params: Map<String, String>
) {
    /** Query parameters of the matched target (outside the primary constructor for binary compatibility). */
    var query: QueryParameters = QueryParameters.Empty
        private set

    /** A match including the target's query parameters. */
    constructor(route: RouteDefinition, params: Map<String, String>, query: QueryParameters) : this(route, params) {
        this.query = query
    }
}

// --- CompositionLocal for Router ---
private val localRouter = CompositionLocal.compositionLocalOf<Router?>(null)

// Helper property to access the current router
/** The property declaration value. */
val LocalRouter: Router?
    @Composable
    get() = localRouter.current

// --- Root Router Composable (Revised to use expect interface) ---

/**
 * Root composable that provides the Router instance via CompositionLocal
 * and delegates rendering to the platform-specific `router.create()`.
 *
 * This component uses the modern @Composable function pattern instead of
 * the class-based Composable interface approach, allowing for better integration
 * with the reactive composition system and proper handling of side effects.
 *
 * @param router The Router instance to use for navigation and rendering
 * @param initialPath The initial path to render
 * @param modifier Optional modifier for styling the container
 */
@Composable
fun RouterComponent(
    router: Router,
    initialPath: String,
    modifier: Modifier = Modifier()
) {
    // Store the previous Router from CompositionLocal
    val previousRouter = localRouter.current

    RouterContext.withRouter(router) {
        try {
            // Provide the new Router via CompositionLocal
            // This makes the router accessible to all child composables
            // through the LocalRouter property
            localRouter.provides(router)

            // Delegate the actual content rendering to the
            // platform-specific Router implementation
            router.create(initialPath)

            // Note: Platform-specific implementations may use LaunchedEffect
            // to handle browser history changes (for JS) or server-side
            // state changes (for JVM).
        } finally {
            // Restore the previous Router when this composable leaves the composition
            localRouter.provides(previousRouter)
        }
    }
}

// --- Router Builder DSL (Remains similar, but uses the interface) ---

/** Contract for router builder. */
interface RouterBuilder {
    /**
     * Executes the route operation.
     *
     * @param path Target path.
     * @param content Composable content emitted by this API.
     */
    fun route(path: String, content: @Composable (RouteParams) -> Unit)
    /**
     * Executes the guarded route operation.
     *
     * @param path Target path.
     * @param guards The guards value.
     * @param content Composable content emitted by this API.
     */
    fun guardedRoute(
        path: String,
        vararg guards: RouteGuard,
        content: @Composable (RouteParams) -> Unit
    )
    /**
     * Sets not found.
     *
     * @param content Composable content emitted by this API.
     */
    fun setNotFound(content: @Composable (RouteParams) -> Unit)
    /**
     * Sets guard fallback.
     *
     * @param content Composable content emitted by this API.
     */
    fun setGuardFallback(content: @Composable (GuardResult) -> Unit)

    /**
     * Lets this router navigate to targets with a query string (`/search?q=…`) and exposes the
     * decoded parameters as [RouteParams.query]. Off by default: without it, query strings are
     * rejected (the private-route contract), so private text can't end up in a URL by accident.
     * Only enable it for routes whose query values are safe to show in the address bar and history.
     */
    fun acceptQueryParameters() {}
}

// Internal implementation for the builder
internal class RouterBuilderImpl : RouterBuilder {
    val routes = mutableListOf<RouteDefinition>()
    var acceptsQuery = false

    override fun acceptQueryParameters() {
        acceptsQuery = true
    }
    var notFoundPage: @Composable (RouteParams) -> Unit =
        { Text("Page not found") }
    var guardFallbackPage: @Composable (GuardResult) -> Unit =
        { result -> Text(result.safeReason) }

    override fun route(path: String, content: @Composable (RouteParams) -> Unit) {
        require(InternalRoutePath.parse(path) != null) { "Route pattern must be an internal path" }
        routes.add(RouteDefinition(path, content))
    }

    override fun guardedRoute(
        path: String,
        vararg guards: RouteGuard,
        content: @Composable (RouteParams) -> Unit
    ) {
        require(InternalRoutePath.parse(path) != null) { "Route pattern must be an internal path" }
        routes.add(RouteDefinition(path, content, guards = guards.toList()))
    }

    fun route(
        path: String,
        content: @Composable (RouteParams) -> Unit,
        title: String? = null,
        description: String? = null,
        canonicalUrl: String? = null
    ) {
        require(InternalRoutePath.parse(path) != null) { "Route pattern must be an internal path" }
        routes.add(RouteDefinition(path, content, title, description, canonicalUrl))
    }

    override fun setNotFound(content: @Composable (RouteParams) -> Unit) {
        notFoundPage = content
    }

    override fun setGuardFallback(content: @Composable (GuardResult) -> Unit) {
        guardFallbackPage = content
    }
}

// Helper function to create a router using the DSL
/**
 * Creates router.
 *
 * @param builder The builder value.
 * @return The resulting value.
 */
expect fun createRouter(builder: RouterBuilder.() -> Unit): Router
