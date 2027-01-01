# Inspectra: feasibility, architecture and roadmap

Status: proposal, 1 January 2027. **Phase 0 is done: all four proofs are a yes.** The results and limits in [`docs/adr/`](adr/README.md). Where they differ from this plan, the records win.

How sure each claim is:
- **[tested]**: run in a throwaway spike. Ktor 3.6.2 on the JVM and the iOS simulator; the buttons on an Android emulator and the iOS simulator.
- **[source]**: read in the library's source or official documentation (section 11).
- **[to prove]**: my engineering judgement. Phase 0 checks it, mostly because it needs a Mac.

## 1. Summary

1. **Everything you listed is feasible except two things.** iOS has no background-task history to read, and no tool can see network traffic it wasn't connected to.
2. **The idea is no longer new.** At least three KMP libraries already combine several inspectors, and others do network inspection with mocking. None is dominant. Inspectra needs a sharper reason to exist than "Chucker for iOS too" (section 2).
3. **"Debug-only" is the wrong boundary.** Testers use SIT and UAT builds, which are usually release-type builds. The boundary should be *internal builds* against *store builds* (section 7).
4. **Use a small tool contract, not a plugin framework.** A tool is an id, a title, a risk level, a screen and a `clear()`.
5. **First release: floating button, network inspector, API mocking.** The other tools follow, cheapest first.
6. **Three items move earlier than in your draft:** proof that store builds contain no Inspectra code, redaction, and a first published snapshot.

## 2. Vision, and the market it enters

Inspectra is an in-app toolbox for developers and testers of KMP apps. It lets them see, and in safe cases simulate, what the app is doing on a real device without an IDE, a proxy or a cable. It belongs to no single app, networking library, database or navigation library.

| Project | Covers | Gap, going by its README | Stars |
| --- | --- | --- | --- |
| [Kick](https://github.com/bartwell/kick) | Ktor, SQLDelight, Room, settings, logs, files, layout, overlay | No mocking or redaction documented. Store builds use stub artifacts | 14 |
| [KmpInspector](https://github.com/waqas028/kmp-inspector) | Floating bubble; network, database, preferences, background work, logs, crashes | No mocking documented. Headers shown in full; masking applies only to sharing, and is opt-in | 36 |
| [Heimdall](https://github.com/gouravhanumante/heimdall-kmp) | Floating bubble; network, database, storage, logs, flags | Alpha. Headers recorded unredacted and request bodies uncapped by default | 0 |
| [WiretapKMP](https://github.com/skymansandy/wiretapKMP) | Ktor, OkHttp, URLSession; mocking, throttling | Network only | 74 |
| [Inspektor](https://github.com/ShreyashKore/inspektor) | Ktor, OkHttp, NSURLSession; overrides | Network only; README says it isn't stable | 72 |

I read READMEs and didn't run these libraries. I found no navigation inspector in any of them.

**Where Inspectra can be better:**
1. **Safe by default.** Redacted *before* storage, memory-only, bounded.
2. **Provably absent from store builds,** checked by CI.
3. **Mocking inside a multi-tool kit,** with fixtures shared between the app and its tests.
4. **Honest about the platform.** The screen says "iOS doesn't expose this" instead of showing an empty tab.
5. **Environment-aware,** so nobody mistakes PROD for UAT.

**Recommendation:** build it if those five matter to you. If you only need a network inspector with mocks on both platforms, adopt WiretapKMP or Inspektor and save the effort. Review this again after Phase 2.

## 3. Feasibility by tool

| Tool | Android | iOS | Shared | Verdict |
| --- | --- | --- | --- | --- |
| Floating button | Full, inside the app's own windows | Full, inside the app's own scene | UI, drag and snap logic | Build first |
| Network inspector | Ktor, OkHttp | Ktor | Almost everything | Build |
| API mocking | Ktor, OkHttp | Ktor | Almost everything | Build |
| Preferences | DataStore, SharedPreferences | DataStore, NSUserDefaults | Model, UI, DataStore adapter | Build |
| Navigation | Any stack the app can hand over | Same | Everything | Build; cheapest |
| Database | Room, SQLDelight | Same | Almost everything | Build, read-only |
| Background tasks | Good through WorkManager | **Pending requests only** | Model, UI | Build last |
| Environment | Full | Full | Everything | Part of the core |

### Network inspector
- **Integration:** one adapter per client. Traffic from the web view, SDKs or an unwrapped client stays invisible, and the UI should say so.
- **Limits:** streaming, SSE and WebSocket bodies are not captured in v1, only their metadata.
- **Pitfall:** Ktor running on the OkHttp engine could be recorded twice. Use one adapter per client.
- **Security:** the highest risk of all the tools, because of tokens and personal data.
- **Performance:** copying a body must never slow the app's own read, so capture stops at a size cap.

### API mocking
- Mocking is the same hook as inspection: record, match, then answer or continue. The two belong in one tool.
- **Limit:** a mock bypasses TLS, DNS and the server. It tests the app's handling, not the connection.

### Database
- **Room 3:** `useReaderConnection` and `usePrepared` are public and in common code, and statements expose column names and types **[source]**. One adapter covers both platforms.
- **Read-only is not automatic.** Room sets `PRAGMA query_only = 1` on its separate reader connections, but a single-connection pool (for example in-memory) shares the writer **[source]**. Free-form SQL should be offered only when Inspectra reads `query_only` back as `1`; otherwise it only browses tables. Checking for the word `SELECT` isn't enough, since `WITH … DELETE` is valid SQL.
- **SQLDelight:** raw queries work, but its cursor gives no column names, so free-form results are weaker than table browsing **[to prove]**.
- Columns the app encrypts itself show as ciphertext. That is correct behaviour.

### Preferences
- DataStore allows one instance per file, so the app must register its own instance. Inspectra can't open the file itself.
- A typed `DataStore<T>` has no keys. The app supplies a `(T) -> Map<String, String>`, or a serializer that Inspectra flattens.
- Read-only in v1.

### Background tasks
- **Android:** `WorkInfo` gives state, tags, constraints, attempts, next run time, output and stop reason (API 31+). It gives the worker class only from WorkManager 2.12.0, and never the input data **[source]**.
- **JobScheduler: leave it out.** WorkManager already uses it underneath, so entries would appear twice.
- **iOS:** `getPendingTaskRequests` returns only requests that haven't run **[source]**. I know of no API for running or past tasks.
- **Alternative for history:** the app reports its own runs through a small `TaskRunLog`. This works the same on both platforms and is the only way to get history on iOS.

### Navigation
- In Navigation 3 the app owns the back stack as a list **[source]**, so no library adapter is needed: `NavigationTool(backStack = { … })`.
- The same function serves Voyager, Decompose or a custom stack.
- Navigation 2 publicly exposes the current entry; access to the full stack needs checking **[to prove]**.
- Route arguments can hold personal data, so they pass through redaction too.

## 4. Architecture

### Modules

```
inspectra-core            tool contract, environment, redaction, bounded buffer, small UI kit
inspectra                 the shell: floating button, tool list, attaching on Android and iOS
inspectra-network         recorder, mock engine, both screens
  inspectra-network-ktor
  inspectra-network-okhttp        (Android, JVM)
inspectra-preferences     incl. SharedPreferences and NSUserDefaults (no extra dependency)
  inspectra-preferences-datastore
inspectra-navigation
inspectra-database
  inspectra-database-room
  inspectra-database-sqldelight
inspectra-tasks           incl. BGTaskScheduler and TaskRunLog
  inspectra-tasks-workmanager     (Android)
ios-tests                 test only: the app that iOS UI tests need to run against
```

Dependency rule: `adapter → its tool → core`, and `shell → core`. Tools never depend on each other, and the shell knows no tool by name. Modules are created in the phase that needs them, not all at the start.

**Choices made to keep it simple:**
- **No domain/data/presentation modules per tool.** A tool is one module with packages `model`, `internal` and `ui`.
- **No separate UI-free modules.** An adapter does pull in Compose, which is acceptable because the code never ships in a store build.
- **No dependency injection framework.** Constructor parameters are enough, and a toolkit must not clash with the host's Koin version.
- **No database of its own.** Captured data stays in memory. Only mock definitions and the button's position are saved.

### Tool contract

```kotlin
interface InspectraTool {
    val id: String
    val title: String
    val risk: ToolRisk              // Observe, Simulate, Modify
    @Composable fun Content()
    fun clear()
}
```

There is no `onStart` or `onStop`. Live queries run inside `Content()` and stop when it leaves the screen, so a closed panel does no work. Only tools that must capture while closed (network) hold a bounded buffer. A new tool is a class in its own module, and nothing else changes.

### What an app writes

```kotlin
val network = NetworkTool(redaction = Redaction.Default + jsonField("nationalId"))

Inspectra.start(
    environment = InspectraEnvironment(name = "UAT", color = Orange, isProduction = false),
    tools = listOf(network, NavigationTool(backStack = { backStack.toList() })),
)

val engine = network.wrap(OkHttp.create())   // the app's own Ktor engine
```

Names are illustrative; Phase 1 settles the API.

## 5. Networking integration and mocking

### Where to hook into Ktor

| Option | Result |
| --- | --- |
| Client plugin using `on(Send)` | **Depends on install order [tested].** Installed before `HttpRequestRetry` it saw 1 of 2 attempts; installed after, 2 of 2 |
| Wrapping the engine | **Sees every attempt [tested].** Mocked 503, then 401, then 200: retry and token refresh ran for real, and the backend got 0 requests |

**Recommendation: wrap the engine.** Shared code then needs only a standard Ktor `HttpClientEngine`, so it never mentions Inspectra, which also solves store-build exclusion.

Lessons from the spike:
- A delayed mock triggers the app's real `HttpRequestTimeoutException` **[tested]**, so timeouts need no special simulation.
- Plain Kotlin delegation (`HttpClientEngine by delegate`) is **silently bypassed [tested]** unless `install` is overridden too.
- Fake responses need Ktor's `callContext()`; the obvious alternatives crash or hang **[tested]**.
- **Cost:** `execute`, `install` and `callContext()` are marked `@InternalAPI`, so a Ktor upgrade can break the adapter. Keep it tiny and test it against each supported Ktor version. A `sendPipeline` plugin passed the mocking tests too and allows the familiar `install(…)` form, but copying a real response with it is untried. Phase 2 decides ([0001](adr/0001-ktor-hook.md)).

For OkHttp, an application interceptor can answer without calling `proceed()`. It sees one logical call, not each redirect, and the documentation should say so.

### Mock rules

- **Match on** method, host, path pattern, query, headers, body (exact, contains, or JSON subset).
- **Answer with** a response (status, headers, body or fixture, delay) or a failure (no connection, timeout).
- **Order:** enabled rules only, highest priority first. Ties go to the earliest in the list. No hidden "most specific wins" scoring.
- **No match:** `PassThrough` by default, or `Fail`, which returns a clear error naming the request. `Fail` suits work on a backend that doesn't exist yet.
- **Visibility:** every mocked row is marked, the response carries an `X-Inspectra-Mock` header, and the floating button shows a badge while any mock is on. Forgotten mocks cause false bug reports.
- The matcher is a pure function, `match(request, rules)`, tested without any client.
- **Not in v1:** response sequences, patching real responses, scripting.

## 6. Floating interface

| | Android | iOS |
| --- | --- | --- |
| Button lives in | A view added to each activity's own window | A small `UIWindow` in the app's scene |
| Panel opens in | Its own activity | A second, full-size window while it is open |
| Permission | None | None |
| App code changed | None | None beyond `start` |

- **Why not the Android "draw over other apps" permission?** It is a special permission testers must grant by hand, and an in-app tool doesn't need it. An in-window view also doesn't trigger the "obscured touch" protection a separate window can **[tested]**.
- **Known Android limit:** dialogs and modal sheets are separate windows, so they cover the button while open. A second way in (launcher shortcut) covers that case.
- **iOS:** a button-sized window avoids pass-through hit-testing, which is [reported](https://livsycode.com/uikit/passthroughwindow-in-ios26-an-overlay-window-that-doesnt-steal-your-gestures/) to misbehave since iOS 18. It works in the simulator **[tested]**; a real device is still to be checked ([0003](adr/0003-ios-button.md)).
- **SwiftUI apps** work too **[tested]**, because nothing wraps the app's root composable. KmpInspector documents that it can't support them on iOS.
- **Behaviour:** drag, snap to the nearest side, stay inside safe areas and above the keyboard, fade when idle, remember position. Colour **and** a short label show the environment, since colour alone fails colour-blind users.
- It can be hidden for a session, and is off in UI tests.

## 7. Keeping it out of store builds

**The problem:** the Android KMP library plugin supports neither build types nor flavors **[source]**, so shared code has no `debugImplementation`. On iOS, debug and release frameworks are built from the same compilation.

**The approach: one wiring module in the host app.**

1. Shared code never mentions Inspectra. It accepts ordinary inputs, such as an engine.
2. A small `:devtools` module holds all Inspectra setup.
3. **Android:** `:androidApp` adds it per variant, for example `debugImplementation` or `qaImplementation`.
4. **iOS:** the framework module adds it only when a Gradle property, set by the internal Xcode configurations, says so. **If the property is missing, Inspectra is left out.**

| Alternative | Why not the default |
| --- | --- |
| No-op artifacts (used by most competitors) | Stub classes still ship, and every module gets a twin that can drift. Possible later as a convenience |
| Runtime flag only | The code is still in the store binary, which you ruled out |
| A Gradle plugin doing it all | Nicest to use, but one more product to maintain. Decide after Phase 2 |

**Proof, not trust:** `scripts/store-check.py` fails if an Inspectra class is in the Android dex or a symbol is in the iOS framework. Each app runs it in its own CI. It also matters for App Review, whose guideline 2.3.1 forbids hidden features.

**Production environment** is a separate question from store builds: an internal build may point at PROD. There, only `Observe` tools start, and only if the app lists them. `Simulate` and `Modify` tools need an explicit opt-in per tool.

## 8. Security and performance

**Security**
- Redaction runs **at capture**, before anything is stored, so copy and share can't leak what was never kept.
- Always masked: `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie`, common API-key headers, and JSON, form or query fields such as `password`, `token` and `secret`.
- A body that should be redacted but can't be parsed is shown as size and type only.
- Apps add rules for headers, fields, columns, preference keys and route arguments. Removing a default takes an explicit call.
- Mock rules match the original request, but only its redacted form is stored.
- No network access, no telemetry, no logging of captured data. "Clear all" empties every tool.

**Performance** (starting values, to be measured in Phase 4)
- Network history: 200 entries, 256 KB per body, 10 MB in total; oldest dropped first. Binary and multipart bodies are metadata only.
- Parsing and formatting happen off the main thread, when a detail screen opens, not at capture.
- Large text is shown in chunks in a lazy list. Tables load in pages.
- One supervised scope owns all work. Cancellation always propagates, and a failure inside Inspectra never fails the app's request.

## 9. Testing and distribution

| Area | How |
| --- | --- |
| Mock matcher, redaction, buffer, snapping | Shared unit tests, plus random-input tests for redaction and the matcher |
| Ktor adapter | The spike's cases: retry, auth refresh, timeout, cancellation, parallel calls, large bodies |
| Room and SQLDelight | Real databases on the host, a device and the simulator, including refused writes |
| Floating button | UI tests on both: rotation, multiple windows, background and return, dialogs |
| Leaks | The activity and the scene are released after closing |
| Store builds | The dex and symbol check, on every pull request |
| Outside use | A real app consumes *published* artifacts, not project modules |

- **Versioning:** one version for all modules, starting at 0.x, with a BOM. `explicitApi()` from day one; Kotlin's ABI check (`checkKotlinAbi`, whose configuration block still needs an opt-in) from the first snapshot.
- **Compatibility:** iOS libraries can't be used by apps on an older Kotlin than they were built with. Build on a stated minimum and test against the latest.
- **Platforms:** Android (minSdk 24 proposed), `iosArm64`, `iosSimulatorArm64`.
- **Publishing:** Maven Central. Any host can build the Apple artifacts while there is no cinterop or CocoaPods **[source]**, but testing needs a Mac. Publish everything from a single host.

## 10. Roadmap

| Phase | Goal | Contents | Done when |
| --- | --- | --- | --- |
| **0. Proofs** (done) | Remove the big unknowns | Throwaway spikes: iOS button window, Android view across activities, leaving Inspectra out of an iOS release framework, engine wrapper on iOS | Each has a yes or no, recorded as a decision record |
| **1. Foundation** (built; iPhone check open) | A button that opens an empty toolbox, safely | Repo, CI, `core`, shell, environment, redaction, store-build check | Works on both platforms; the store check fails when Inspectra is added on purpose |
| **2. Network and mocking** | The first useful release | `network`, Ktor, then OkHttp; inspector first, mocking second; **0.1 snapshot** | A second real app uses it from the published artifact |
| **Review** | Continue, narrow or stop | Compare with section 2's alternatives | You decide |
| **3a. Cheap inspectors** | Breadth at low cost | Navigation, preferences | The tool contract needed no change for them |
| **3b. Costly inspectors** | Depth | Database (Room, then SQLDelight), background tasks | Writes refused; iOS limits shown in the UI |
| **4. Hardening** | 1.0 | Measurements, security review, API freeze, guides, Maven Central release automation | Budgets met; API check in place |

Dependencies: 0 → 1 → 2 → everything else. 3a and 3b are independent of each other.

**Changes to your draft order:**
- Store-build exclusion moves from Phase 4 to 0 and 1, because it shapes the integration API.
- Redaction moves from Phase 2 to 1, because every tool uses it.
- A first snapshot moves from Phase 4 to 2, because an API no outside app has used isn't validated.
- Phase 3 is split, since navigation costs far less than the database.

### Main risks

| Risk | Likelihood | Response |
| --- | --- | --- |
| iOS button window misbehaves on a real device, on iPad or with several scenes | Low to medium | Passed in the simulator; check a device early in Phase 1. Fallback: the app wraps its root composable |
| Ktor changes its internal APIs | Medium | Tiny adapter, version test matrix |
| Compose or Kotlin version conflicts with host apps | Medium | Few dependencies, stated minimum versions, BOM |
| Scope outgrows one maintainer | High | Review after Phase 2; a tool ships only when complete |
| An existing library gets there first | Medium | Focus on the five differences in section 2 |
| Secrets in an unusual field get captured | Medium | Memory only, capped, app-specific rules |

### Requirements I would change

| You wrote | I suggest |
| --- | --- |
| Debug builds only | Internal builds, including SIT and UAT release builds; never store builds |
| JobScheduler support | Drop it; WorkManager covers it |
| Execution history of background tasks | Only what WorkManager keeps, plus what the app reports |
| Automatic redaction of sensitive data | Automatic for known names; it can't recognise every secret |
| Database modification with safeguards | Not before 1.0 |
| SharedPreferences as a future tool | Part of the preferences tool from its start |
| iOS and Ktor only | URLSession is a likely request from Swift apps; decide at the review |

### Effect on kmp-mobile-template

The template is a natural first host: Inspectra could replace Chucker there and fill its documented iOS gap. That later needs an ADR, a way to wrap the engine on iOS, and read access to the back stack. Nothing was changed there.

## 11. Sources

- Ktor 3.6.2 source: [HttpSend](https://github.com/ktorio/ktor/blob/3.6.2/ktor-client/ktor-client-core/common/src/io/ktor/client/plugins/HttpSend.kt), [HttpClientEngine](https://github.com/ktorio/ktor/blob/3.6.2/ktor-client/ktor-client-core/common/src/io/ktor/client/engine/HttpClientEngine.kt)
- [Android KMP library plugin](https://developer.android.com/kotlin/multiplatform/plugin)
- [Room 3 releases](https://developer.android.com/jetpack/androidx/releases/room3); source of `room3-runtime` 3.0.3 and `sqlite` 2.7.1
- [WorkInfo](https://developer.android.com/reference/androidx/work/WorkInfo)
- [BGTaskScheduler](https://developer.apple.com/documentation/backgroundtasks/bgtaskscheduler)
- [Navigation 3 in Compose Multiplatform](https://kotlinlang.org/docs/multiplatform/compose-navigation-3.html)
- [Publishing KMP libraries](https://kotlinlang.org/docs/multiplatform/multiplatform-publish-lib-setup.html), [ABI validation](https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html)
- [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- Library READMEs and star counts: GitHub, 1 January 2027

Not checked against documentation in this round: SQLDelight's cursor, Navigation 2's stack access, OkHttp interceptors, DataStore's single-instance rule, and Android window behaviour. Those statements are from general knowledge.
