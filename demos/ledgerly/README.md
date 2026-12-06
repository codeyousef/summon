# Ledgerly — Summon showcase

An invoicing app built entirely with Summon: typed styles (`TypedStyleSheet`), the HTML DSL,
Summon components, and Summon's routing, state, network, passkey, adaptive, and cross-window APIs.
There is no hand-written HTML, CSS, or JavaScript. The server renders the page shell with
`respondSummon`; the client bundle mounts the app.

| Screen | Path | Shows |
|---|---|---|
| Invoices | `/app/invoices` | summon-adaptive toolbar, routines, ⌘K command bar (WASM build for the video) |
| Sign-in | `/login?next=…` | summon-passkeys, SSR middleware redirect |
| Customers | `/app/insights` | Query cache, mutations, network interceptor inspector |
| New invoice | `/app/invoices/new` | FormController |
| Reports | `/app/reports` | Suspense, ErrorBoundary |
| Handoff | `/handoff?device=desk` | StateSnapshotRegistry restore and merge |
| Collections + preview | `/app/collections`, `/preview` | WindowManager, BroadcastChannel, SyncedStorage, DragCoordinator |

## Run

```bash
cd demos/ledgerly
../../gradlew jsBrowserDevelopmentWebpack wasmJsBrowserDevelopmentWebpack installJvmDist
build/install/ledgerly-showcase-jvm/bin/ledgerly-showcase 4300 build/dist/js
```

The build substitutes the Summon modules from this checkout (`includeBuild("../..")`).

## Record the demo videos

The recorder drives a 1920×1080 stage page (itself a Summon page, `/stage`) with Playwright and
captures it through the Chrome DevTools screencast. It needs `ffmpeg` and the Playwright install in
`e2e-tests`:

```bash
cd demos/ledgerly/recorder
ln -sfn ../../../e2e-tests/node_modules node_modules
node v1-adaptive.mjs   # … v7-cross-window.mjs; videos land in demos/ledgerly/build/videos
```

The passkey video uses a CDP virtual authenticator in place of a hardware or platform
authenticator. The macro compiler uses a deterministic offline stand-in for the language model.

The bundled Inter font is licensed under the SIL Open Font License (`src/jvmMain/resources/fonts/OFL.txt`).
