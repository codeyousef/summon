# Passkeys

`summon-passkeys` adds passwordless sign-in with passkeys (WebAuthn). The browser side runs on
JS and WASM. The server side runs on the JVM, and verification is delegated to Yubico's
`webauthn-server-core`: origin, RP ID, challenge, user presence and verification, signature, and
signature counter.

```kotlin
implementation("codes.yousef:summon-passkeys:<version>")
```

## Server (JVM)

```kotlin
val relyingParty = PasskeyRelyingParty(
    PasskeyConfig(
        rpId = "invoices.example.com",            // registrable domain ("localhost" in development)
        rpName = "Invoice Manager",
        origins = setOf("https://invoices.example.com")
    ),
    credentials = MyDatabasePasskeyStore(),       // implements PasskeyCredentialStore
    ceremonies = MyRedisCeremonyStore()           // optional: shared challenge storage for multi-node
)
val passkeys = PasskeyEndpoints(relyingParty)

// Ktor: mounts POST /api/passkeys/{register,login}/{options,verify}
routing {
    passkeyRoutes(
        passkeys,
        currentUser = { sessions.get<UserSession>()?.toPasskeyUser() },   // null → 401 for registration
        onSignedIn = { signedIn -> sessions.set(UserSession(signedIn.username)) }
    )
}
```

For Spring, Quarkus, or Aether, call `PasskeyEndpoints` from your own handlers. Each method takes
the request body and returns a status and a JSON body:

```kotlin
// Spring MVC (a WebFlux handler is the same)
@PostMapping("/api/passkeys/login/verify")
fun verifyLogin(@RequestBody body: String, session: HttpSession): ResponseEntity<String> {
    val response = passkeys.verifyLogin(body)
    response.signedIn?.let { session.setAttribute("user", it.username) }
    return ResponseEntity.status(response.status).contentType(MediaType.APPLICATION_JSON).body(response.body)
}
```

- `PasskeyUser` identifies the signed-in account. Give each account a stable random handle
  (`PasskeyUser.newUserHandle()`), never an email address.
- Passkeys are created as discoverable credentials, so users can sign in without typing a
  username. User verification (PIN or biometrics) is required by default.
- Challenges are single-use and expire after five minutes. A registration can only be completed
  by the user who started it. A falling signature counter (a cloned authenticator) is rejected.
- `PasskeyAuthenticationProvider` plugs into Summon's security model: `PasskeyCredentials` in,
  an authenticated `PasskeyPrincipal` out.

## Client (JS / WASM)

```kotlin
val passkeys = PasskeyFlows(HttpPasskeyServerApi(network, "/api/passkeys"))

PasskeyRegisterButton(passkeys, onOutcome = ::report)    // for signed-in users
PasskeySignInButton(passkeys, onOutcome = ::report)

// Or drive the flows yourself:
when (val outcome = passkeys.signIn()) {
    is PasskeyOutcome.SignedIn -> navigate("/invoices")
    PasskeyOutcome.Cancelled -> Unit
    PasskeyOutcome.Unsupported -> showPasswordForm()
    is PasskeyOutcome.Failed -> showError(outcome.message)
}
```

- The client uses the WebAuthn Level 3 JSON API (`PublicKeyCredential.parseCreationOptionsFromJSON`
  / `toJSON()`). Browsers without it report `PasskeyOutcome.Unsupported`.
- `signIn(conditional = true)` offers passkeys through autofill. Check
  `platformPasskeyClient().isConditionalMediationAvailable()` first.
- Browser failures map to typed outcomes: dismissed prompts and missing passkeys become
  `Cancelled`, and a passkey that already exists for the account becomes a `Failed` with a clear
  message.

## Verification

- JVM tests run real ceremonies through a software authenticator: P-256 keys, CBOR attestation
  objects, and ES256 assertions. They cover phishing origins, replayed and expired challenges,
  tampered signatures, unknown passkeys, cloned authenticators, missing user verification, and
  registrations completed by another user.
- `e2e-tests/tests/adaptive-passkeys.spec.ts` runs real browser ceremonies through Chromium's
  virtual authenticator against the demo's JVM server, on both JS and WASM:

```bash
(cd e2e-tests/fixtures/adaptive && ../../../gradlew installJvmDist jsBrowserDevelopmentWebpack wasmJsBrowserDevelopmentWebpack)
cd e2e-tests && SUMMON_ADAPTIVE_BACKEND=jvm npx playwright test --config=playwright.adaptive.config.ts \
  --project=js-chromium --project=wasm-chromium tests/adaptive-passkeys.spec.ts
```
