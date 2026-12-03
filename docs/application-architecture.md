# Application Architecture (0.9.0)

Summon 0.9.0 standardizes how applications load data, handle forms, intercept requests, recover
from failures, move state between instances, and talk to the network. Everything below lives in
`summon-core` and works on JVM, JS, and WASM unless noted.

| Feature | Package | Entry points |
|---|---|---|
| Query/mutation cache | `codes.yousef.summon.query` | `QueryClient`, `QueryClientProvider`, `rememberQuery`, `rememberMutation` |
| Form state | `codes.yousef.summon.components.forms` | `FormController`, `rememberFormController` |
| SSR middleware | `codes.yousef.summon.ssr.middleware` | `SsrPipeline`, `SsrMiddleware`, `respondSummonPipeline` (Ktor) |
| Suspense & error boundaries | `codes.yousef.summon.components.feedback` | `Suspense`, `ErrorBoundary`, `rememberSuspenseResource` |
| State snapshots | `codes.yousef.summon.state.snapshot` | `StateSnapshotRegistry`, `AppStateSnapshot`, `ConflictResolver` |
| Network layer | `codes.yousef.summon.network` | `NetworkAdapter`, `NetworkInterceptor`, `MessageTransport` |
| Hydration slices | `codes.yousef.summon.hydration` | `PublicStateSlices` |

## Shared hydration slices

Several features ship server state to the client. They share the single audited
`PublicHydrationState` payload as named slices:

```kotlin
val publicState = PublicStateSlices.Empty
    .withQueries(queryClient)            // "queries"
    .withSnapshot(registry.snapshot())   // "snapshot"
    .toPublicHydrationState()

renderer.renderPrivateShell(publicState) { App() }

// Client, before the first composition:
val slices = PublicStateSlices.fromDocument()
slices.hydrateQueries(queryClient)
slices.snapshot()?.let(registry::restore)
```

`fromDocument()` reads both server encodings (`summon-state` from `renderPrivateShell` /
`renderComposableRootWithHydration`, and `summon-public-state` from the SSR renderers). The
64 KiB public-state limit applies to the combined payload.

## Query/mutation cache

```kotlin
val client = QueryClient(defaultOptions = QueryOptions(staleTimeMillis = 30_000))

@Composable
fun OverdueInvoices() {
    val invoices by rememberQuery(QueryKey("invoices", "overdue"), serializer = ListSerializer(Invoice.serializer())) {
        api.overdueInvoices()
    }
    val remind = rememberMutation<String, Unit>(invalidates = { _, _ -> listOf(QueryKey("invoices")) }) { id ->
        api.sendReminder(id)
    }
    when {
        invoices.isLoading -> Loading()
        invoices.isError -> Text("Could not load invoices")
        else -> invoices.data.orEmpty().forEach { invoice ->
            Button(onClick = { remind.mutate(invoice.id) }, label = "Remind ${invoice.customer}")
        }
    }
}

QueryClientProvider(client) { OverdueInvoices() }
```

- **Caching**: entries are keyed by `QueryKey`; fresh data (within `staleTimeMillis`) is served
  without a request.
- **Deduplication**: concurrent fetches of a key share one in-flight request.
- **Revalidation**: stale observed queries refetch on window focus, network reconnect, and
  `refetchIntervalMillis`. Each trigger can be disabled per query.
- **State**: `QueryState` exposes `isLoading`, `isError`, `isSuccess`, `isFetching`, `data`,
  and `error`. A failed refetch keeps the previous data.
- **Mutations**: `Mutation.mutate`/`mutateAsync` track `IDLE → PENDING → SUCCESS/ERROR`, and a
  successful run invalidates the keys returned by `invalidates` (prefix match).
- **Eviction**: an unobserved entry is dropped after `gcTimeMillis`.
- **SSR**: `fetchQuery(key, serializer = …)` on the server, then `withQueries`/`hydrateQueries`.
  The client adopts server data without refetching while it is fresh.

## Form state

`FormController` owns the form's interaction state. Validation rules (and protection against
stale async results) stay in the existing `FormValidationState`.

```kotlin
val form = rememberFormController(mapOf("customer" to "", "amount" to ""))
form.register("customer", listOf(Validator.Required("Customer is required")))
form.register("amount", listOf(Validator.Required()), asyncValidator = amountLimitValidator)

val customer = form.field("customer")
TextField(value = customer.value, onValueChange = customer.onValueChange, isError = customer.error != null)
customer.error?.let { Text(it) }

Button(onClick = { scope.launch { form.submit { values -> api.createInvoice(values) } } },
       label = if (form.submission.isSubmitting) "Saving…" else "Save")
```

- Values, touched flags, dirty flags (compared with the initial values), and errors are observable.
- Errors are reported only for touched fields; submit marks every field touched.
- `submit` runs sync and async rules, blocks invalid forms, ignores concurrent submits, and records
  `isSubmitting`, `submitCount`, and handler failures in `submission`.
- `reset(values)` sets a new baseline for dirty tracking.

> The pre-existing `components.input.FormState` (used by the `Form` composable) is unchanged.

## SSR middleware

```kotlin
val currentUser = RequestAttributeKey<User>("user")

val pipeline = SsrPipeline(
    provideAttribute(currentUser) { request -> sessions.userFor(request.cookies["session"]) },
    redirectWhen("/login") { call -> call.request.path.startsWith("/app") && currentUser !in call.context },
    responseHeader("Cache-Control", "private, no-store"),
    SsrMiddleware { call, next ->
        call.headers.setCookie(ResponseCookie("seen", "1", maxAgeSeconds = 86_400))
        next()
    }
)

// Ktor
get("/{...}") { call.respondSummonPipeline(pipeline) { App() } }

// Inside composables
val user = requestAttribute(currentUser)
```

- Middleware runs in order before rendering; return `call.redirect(...)` or `call.respond(...)`
  to short-circuit.
- Headers and cookies are validated (no CR/LF, RFC 6265 token rules, `SameSite=None` requires `Secure`).
- `call.status` changes the rendered page's status (for example 404).
- For other frameworks, call `pipeline.handle(request) { call -> html }` and write the returned
  `SsrResponse`.

## Suspense and error boundaries

```kotlin
ErrorBoundary(
    onError = { logger.error(it) },
    fallback = { error, reset ->
        Text("Invoices failed to load")
        Button(onClick = reset, label = "Retry")
    }
) {
    val invoices = rememberSuspenseResource("overdue") { api.overdueInvoices() }
    Suspense(fallback = { Loading() }) {
        invoices.read().forEach { InvoiceRow(it) }
    }
}
```

- A boundary renders its content inside a layout-transparent element (`display: contents`).
  If the content throws, **everything it rendered is discarded** and the fallback renders in its
  place. This holds on every renderer: the JVM renders speculatively and keeps hydration ids
  continuous, JS purges the element cache, and WASM detaches the nodes and releases their handlers.
- `SuspenseResource.read()` suspends the nearest `Suspense` while loading and throws the failure
  once it has failed, which the nearest `ErrorBoundary` catches. Suspension passes through error
  boundaries; real errors pass through `Suspense`.
- `reset` (or a hoisted `ErrorBoundaryState.reset()`) clears the error and retries.
- During SSR, unresolved resources render the fallback. Resolve data first and use
  `SuspenseResource.ready(value)` to server-render the content.

## State snapshots and instance hydration

```kotlin
val registry = StateSnapshotRegistry(instanceId = tabId)
registry.register("ui.filter", filterState, String.serializer())
registry.register("cart.items", cartState, ListSerializer(CartItem.serializer()))

val snapshot = registry.snapshot(SnapshotSlice.prefix("cart."))   // partial snapshot
val text = snapshot.encode()                                       // send anywhere

other.restore(AppStateSnapshot.decode(text)!!)                     // fresh instance
other.merge(remote, base = lastSynced)                             // divergent instances
other.merge(remote, base = lastSynced) { conflict -> ConflictResolution.Merged(combine(conflict)) }
```

- Every local write bumps a Lamport clock, so revisions order writes causally without
  synchronized wall clocks.
- `merge` adopts remote-only changes, keeps local-only changes, and passes keys changed on both
  sides (relative to `base`) to the resolver. Built-in resolvers are `LastWriterWins` (the
  default; converges on every instance), `PreferLocal`, and `PreferRemote`.
- Reports list applied keys, conflicts with their resolutions, and entries that failed to decode
  (those are left unchanged).

## Pluggable network layer

```kotlin
val network = HttpClientNetworkAdapter()        // Summon's bounded fetch / JDK client
    .withInterceptors(
        defaultHeader("Authorization") { session.token?.let { "Bearer $it" } },
        NetworkInterceptor { request, proceed -> tracer.span(request.url) { proceed(request) } }
    )

NetworkAdapterProvider(network) { App() }
val invoices = rememberQuery(QueryKey("invoices")) { network.execute(HttpRequest("/api/invoices")).body }
```

- `NetworkAdapter` is a single-method interface over Summon's `HttpRequest`/`HttpResponse`, so
  any transport fits: a Ktor client, OkHttp, a test double, or a custom protocol.
- Interceptors run in order around the transport and can rewrite requests, map responses, or
  short-circuit.
- `MessageTransport`/`MessageTransportFactory` abstract bidirectional channels.
  `WebSocketTransportFactory` wraps Summon's bounded WebSocket client.

**Default transport.** The roadmap originally proposed a Ktor-based default. 0.9.0 uses Summon's
existing bounded `HttpClient` instead. It keeps the byte limits, redirect policy, and CSRF
handling already enforced in 0.8, and avoids shipping a second HTTP stack in browser bundles.
A Ktor-backed adapter is a few lines:

```kotlin
class KtorNetworkAdapter(private val client: io.ktor.client.HttpClient) : NetworkAdapter {
    override suspend fun execute(request: HttpRequest): HttpResponse {
        val response = client.request(request.url) {
            method = io.ktor.http.HttpMethod.parse(request.method.name)
            request.headers.forEach { (name, value) -> headers.append(name, value) }
            request.body?.let { setBody(it) }
        }
        return HttpResponse(response.status.value, response.status.description,
            response.headers.entries().associate { it.key to it.value.joinToString(",") }, response.bodyAsText())
    }
}
```
