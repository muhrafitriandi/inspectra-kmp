# Design: simple integration and redaction

Status: **proposal, waiting for approval**. Date: 2 January 2027. No code has changed yet.

Once approved, it replaces [0004](../adr/0004-store-builds.md) (nothing at all in store builds), the environment part of [0005](../adr/0005-toolbox.md), and GitHub Packages.

## 1. What a developer does

Two things on each platform: declare the dependency, and call `inspect()` once at startup.

| | Android | iOS |
| --- | --- | --- |
| Dependency | `:androidApp` | `iosMain` of the module that builds the framework |
| Who picks real or no-op | Build type | Xcode's build configuration |
| Call `inspect()` in | `Application.onCreate`, after dependency injection | The iOS startup function, after dependency injection |

No extra repository, token, environment, tool list, manifest change, Swift code or Gradle plugin. `commonMain` never mentions Inspectra.

### Version catalog

```toml
[versions]
inspectra = "0.1.0"

[libraries]
inspectra-ktor = { module = "io.github.muhrafitriandi.inspectra:inspectra-ktor", version.ref = "inspectra" }
inspectra-ktor-noop = { module = "io.github.muhrafitriandi.inspectra:inspectra-ktor-no-op", version.ref = "inspectra" }
```

### Android

```kotlin
// androidApp/build.gradle.kts
debugImplementation(libs.inspectra.ktor)
releaseImplementation(libs.inspectra.ktor.noop)
```

```kotlin
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin { androidContext(this@MyApplication) }
        get<HttpClient>().inspect()
    }
}
```

### iOS

```kotlin
// composeApp/build.gradle.kts
val isDebug = providers.environmentVariable("CONFIGURATION").orNull.orEmpty().startsWith("Debug")

kotlin.sourceSets.iosMain.dependencies {
    implementation(if (isDebug) libs.inspectra.ktor else libs.inspectra.ktor.noop)
}
```

```kotlin
// composeApp/src/iosMain, the function that Swift already calls
fun initKoin() {
    initKoin(buildEnvironment)
    KoinPlatform.getKoin().get<HttpClient>().inspect()
}
```

Koin is only the example. Any way of getting the app's client works.

## 2. Public API

```kotlin
// inspectra-ktor and inspectra-ktor-no-op, Android and iOS
fun HttpClient.inspect(redact: Set<String> = emptySet())

// inspectra-okhttp and inspectra-okhttp-no-op, Android
fun OkHttpClient.Builder.inspect(redact: Set<String> = emptySet()): OkHttpClient.Builder
```

- The first call also starts Inspectra: the button, the network inspector and mocking.
- A second call on the same Ktor client does nothing. The first call's names stay.
- The real library and the no-op have the same package, name and parameters. Only standard types appear, so the no-op needs no copy of any Inspectra class.
- `Inspectra.start(...)`, `InspectraEnvironment` and `isProduction` go away. The button gets one standard look.
- Writing your own tools, and opening the panel from your own button, stay out of this version's public API: whatever release code can call must also exist in the no-op. We add them when somebody needs them.

On Android, Inspectra needs the `Application`. A startup provider in the real library's own manifest remembers it, so developers don't pass it. The no-op has no provider and no manifest entry.

## 3. Redaction

### API: an option of `inspect()`

```kotlin
get<HttpClient>().inspect(redact = setOf("X-Client-Id"))
```

| Option | Verdict |
| --- | --- |
| **A. Parameter of `inspect()`** | **Chosen.** One place, can't be forgotten or called too late, and the no-op only needs a `Set<String>` |
| B. A global `Inspectra.redact(...)` | Calls made before it would be stored unmasked. Hidden shared state |
| C. A configuration object or builder | The no-op would need a copy of it, which can drift. Nothing to configure yet besides names |

To keep one list for both platforms, put plain names in `commonMain`. That isn't a reference to Inspectra, and the app's own HTTP log can use the same list:

```kotlin
// commonMain
val SensitiveHeaders = setOf("X-Client-Id")

// androidApp and iosMain
get<HttpClient>().inspect(redact = SensitiveHeaders)
```

It is called `redact` and not `redactHeaders` because a name is masked wherever it occurs: request and response headers, JSON fields, form fields and URL queries. A token is as secret in a body as in a header.

### Rules

1. **Always on.** Names given to `redact` add to the defaults. Nothing in this API can switch a default off.
2. **Matching ignores case** and punctuation: `X-Client-Id`, `x-client-id` and `xClientId` are one name.
3. **Requests and responses** go through the same function, on both platforms and for Ktor and OkHttp.
4. **The value becomes `•••`.** Its length isn't shown either.
5. **A client uses its own list.** Apps with several clients pass the same list to each.

Masked without any setup, among others:

| Kind | Names |
| --- | --- |
| Exact headers | `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie`, `X-Api-Key`, `X-Auth-Token`, `X-CSRF-Token` |
| Any name containing | password, passwd, passphrase, passcode, secret, token, credential, api key, private key, access key, authorization, cookie, session id, signature, jwt |
| Exactly | pwd, pass, pin, otp, cvv, cvc, auth, session, sig |

Also masked: passwords inside URLs, and sensitive query values in the `Location` header and in error messages.

### Where it happens

```
Ktor or OkHttp adapter -> mask -> stored in memory -> screen, copy, "Mock this call"
```

| Place | What can be there |
| --- | --- |
| Screen, clipboard, history | Masked values only, because the real ones were never stored |
| Logs | Inspectra logs no network data |
| Disk | No calls. Only mocks, as someone typed them; a mock made from a call leaves out masked headers |
| Export | Doesn't exist. It would read the masked history |

### Two gaps to close

Found while checking today's code:

1. **Headers are masked a moment too late.** They are handed unmasked to a background worker, and the response's headers stay in memory until the call ends. Nothing can show them, but your rule is stricter. **Change:** mask them in the adapter's own call, before anything is kept.
2. **Error messages are only searched for URLs.** A library could quote a header's value in an error. **Change:** replace the values of that call's masked headers in its error message.

One thing remains: a response **body** can only be masked once it is complete, so up to 256 KB of it is in memory unmasked while it arrives. Nothing can show it. If the call breaks off, it is dropped.

### What redaction can't do

- It judges by name. A secret in a field called `data`, in free text or in a URL's path needs a name of its own in `redact`, or can't be recognised at all. Bodies that aren't JSON or forms therefore show only their size.
- It can't reach the app's own logs. Ktor's `Logging` plugin needs its own `sanitizeHeader`.

## 4. Libraries

```
inspectra-ktor ----+
                   +--> inspectra-network --> inspectra-core
inspectra-okhttp --+--> inspectra ----------> inspectra-core

inspectra-ktor-no-op      Ktor and the Kotlin standard library only
inspectra-okhttp-no-op    OkHttp and the Kotlin standard library only
```

| Library | Android | iOS | Apps name it |
| --- | --- | --- | --- |
| `inspectra-ktor`, `inspectra-ktor-no-op` | yes | yes | yes |
| `inspectra-okhttp`, `inspectra-okhttp-no-op` | yes | no | yes |
| `inspectra`, `inspectra-network`, `inspectra-core` | yes | yes | no, they come along |

- `inspectra-network-ktor` and `inspectra-network-okhttp` get these shorter names now, while nobody depends on them.
- One no-op source file serves Android and iOS. OkHttp has its own, so that it doesn't bring Ktor along.
- A no-op is one empty function: about 2 KB on Android and 5.5 KB for iOS.

**Lowest Ktor version: 3.3.3.** Libraries are built against the lowest version, so that Inspectra never raises the version in an app's debug build only.

| Ktor | Result |
| --- | --- |
| 3.2.0 | A minified Android release build **fails**: Android's R8 rejects a name inside this Ktor version when `minSdk` is low |
| 3.2.3 | Release builds work, but a broken connection isn't always noticed, also without Inspectra |
| 3.3.3 | All 20 adapter tests pass |
| 3.6.2 | All 20 adapter tests pass, also when attached to a finished client |

CI will run the adapter's tests on the lowest and the newest version.

## 5. Checked on kmp-mobile-template

A throwaway copy of the real project, with the setup of section 1 in `androidApp` and `composeApp`, `redact` included.

| Build | Result |
| --- | --- |
| Android `devDebug` app | Builds, contains Inspectra |
| Android `devRelease` app, minified | Builds, **no mention of Inspectra at all**: R8 removed even the no-op |
| `devBenchmarkRelease`, `devNonMinifiedRelease` | Compile, with the no-op only |
| `prodDebug` / `prodRelease` dependencies | Real library / no-op only |
| iOS shared code, `Debug-Dev` and `Debug-QA` | Compiles, with the real library |
| iOS shared code, `Release-Prod` and `Release-QA` | Compiles, with the no-op only |
| The template's architecture tests, module rules and ktlint | Pass |
| `commonMain` | Not touched |

Not checked yet: running it on a device or simulator, linking the iOS framework (needs a Mac), and the real `inspect()`. The copy used a stand-in with the final signature and all real Inspectra libraries behind it.

What changes in the template later: two dependency lines and one call on each platform, two lines in the version catalog, and a decision record, which its rules require for a new library.

- It has a second client, `MediaHttpClient`, for images. It needs its own `inspect()` if its calls should show.
- Its `X-Client-Id` header isn't in the defaults, so it belongs in `redact`.
- Chucker can stay or go. With both, Android shows calls twice, in two tools.

## 6. Build variants

### Android

| Variant | What happens |
| --- | --- |
| Flavours (`dev`, `qa`, `prod`) | Nothing to do. `prodDebug` has Inspectra, `devRelease` doesn't |
| A build type of your own, such as `uat` | Add one line: `"uatImplementation"(libs.inspectra.ktor)`, or the no-op. Without it the build fails at `inspect()`, so it can't be forgotten |
| `benchmarkRelease`, `nonMinifiedRelease` (generated for baseline profiles) | Get the no-op through `releaseImplementation` |
| Both libraries in one variant | The build fails on duplicate classes |

Put the dependency and the call in the **app module**. A shared module is compiled once for debug and release, so it can't choose.

### Xcode

| Situation | What happens |
| --- | --- |
| `Debug`, `Debug-Dev`, `Debug-QA` | Real library |
| `Release`, `Release-Prod` | No-op |
| Any other name, such as `Staging` | No-op. Add the name to the `isDebug` condition if it should have Inspectra |
| `CONFIGURATION` missing (Android Studio, command line) | No-op |
| A release configuration whose name starts with `Debug` | **Gets the real library.** Names must not lie: the store check catches it |
| A framework built ahead of time, such as an XCFramework | `CONFIGURATION` isn't set, so it has the no-op. Set the variable for an internal build |

Switching between debug and release recompiles the shared module's iOS code.

## 7. Ktor and OkHttp differences

| | Ktor (Android and iOS) | OkHttp (Android) |
| --- | --- | --- |
| Attached | After the client is built | While it is built, after the app's own interceptors |
| Shows | Every attempt: retries, redirects, token refresh | One call as the app sees it, redirects included |
| Redaction rules, defaults and result | Same | Same |
| Headers added later by the engine or system (`Host`, cookies of `NSURLSession` or a `CookieJar`) | Not shown | Not shown |
| Several `Set-Cookie` headers | iOS can join them into one. Masked either way | One each |
| Server-sent events, WebSockets, streamed uploads | Start and size only | Start and size only |

Use one adapter for each client. A Ktor client that runs on OkHttp takes only the Ktor one.

## 8. Limits

- **Calls before `inspect()`** aren't recorded. That can be a request which starts during dependency injection.
- **Creating the client early:** asking for it at startup builds it then, also in release. In the template that is a lazy singleton today. Building a client sends nothing.
- **Each client needs its own call,** including copies made with `client.config { }` and clients that are recreated.
- **Other processes:** on Android, Inspectra works in the app's main process only.
- **Mocking isn't blocked** in a debug build that talks to production. Mocks change answers on that device only, do nothing until someone makes one, and the button then says `MOCK`.
- **Kotlin:** apps need 2.4 or newer today. Whether older ones can work is checked during the build, and is not promised.
- **Compose:** Inspectra brings Compose into debug builds, and can raise its version there. Release builds are not affected.

## 9. Release safety

1. The no-op depends on no other Inspectra library, so Gradle can't bring the real one along.
2. CI compiles the same sample code against both, on Android and iOS, so that the two can't drift apart.
3. `scripts/store-check.py` gets a mode for this design: it accepts the no-op (in an app without minification its one class stays), and fails on anything from the recorder, screens, button or mocks.
4. In release, `inspect()` is one empty function. It records nothing, starts nothing and stores nothing. What stays is the lookup of the client, and the names in `redact` unless the optimiser removes them.

## 10. Publishing

- **Maven Central**, which nearly every project already uses. GitHub Packages and its workflow go away.
- **One version** for all libraries: `0.1.0-alpha01`, then `0.1.0`. No snapshots, as those need an extra repository.
- **A tag** such as `v0.1.0` runs the checks, publishes everything from one machine, and creates a GitHub Release with notes.
- **Owner's setup, once:** a Maven Central account through GitHub, a signing key, and four repository secrets.
- A published version can't be changed or removed.

## 11. Order of work

1. `inspect()` on a finished client starts everything; the environment goes away.
2. Redaction: the `redact` parameter and the two gaps.
3. The no-ops, new names, lowest Ktor version, parity check and store check.
4. Maven Central, and the new setup guide.
5. Try it in `kmp-mobile-template`, on a branch.

Steps 1 to 3 are one pull request, step 4 is another. iOS tests run only when asked for, and are needed once before the first release.

## 12. To decide

1. **`redact` masks names everywhere,** not only in headers. Agreed?
2. **Lowest Ktor version 3.3.3.** Agreed?
3. **A tiny no-op in release** replaces "nothing at all". Already your preference; approving this document makes it final.
