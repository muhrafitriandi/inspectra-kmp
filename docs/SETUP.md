# Add Inspectra to an app

Debug builds get the real library and release builds an empty one. You add the dependency and call `inspect()` once. Shared code (`commonMain`) never mentions Inspectra.

Needs Kotlin 2.4 or newer, and Ktor 3.3.3 or OkHttp 4.12 or newer. The iOS targets are `iosArm64` and `iosSimulatorArm64`.

It comes from Maven Central, so a project with `mavenCentral()` needs no other repository. To try a change of your own, run `./gradlew publishToMavenLocal` in this repository and add `mavenLocal()` to your project's repositories.

## Version catalog

```toml
[versions]
inspectra = "0.1.0-alpha01"

[libraries]
inspectra-ktor = { module = "io.github.muhrafitriandi.inspectra:inspectra-ktor", version.ref = "inspectra" }
inspectra-ktor-noop = { module = "io.github.muhrafitriandi.inspectra:inspectra-ktor-no-op", version.ref = "inspectra" }
```

## Android

In the app module:

```kotlin
debugImplementation(libs.inspectra.ktor)
releaseImplementation(libs.inspectra.ktor.noop)
```

At the end of `Application.onCreate`, once the app's client can be had:

```kotlin
get<HttpClient>().inspect()
```

`get` is Koin's. Any way to get the client works. A build type of your own needs a line too, such as `"uatImplementation"(libs.inspectra.ktor)`.

A dialog covers the button. Long-press the app's icon and choose "Inspectra" instead (Android 7.1 and later).

## iOS

In the module that builds the framework. Xcode sets `CONFIGURATION`; without it, the build gets the empty library:

```kotlin
val isDebug = providers.environmentVariable("CONFIGURATION").orNull.orEmpty().startsWith("Debug")

kotlin.sourceSets.iosMain.dependencies {
    implementation(if (isDebug) libs.inspectra.ktor else libs.inspectra.ktor.noop)
}
```

In `iosMain`, at the end of the function that Swift calls when the app starts:

```kotlin
KoinPlatform.getKoin().get<HttpClient>().inspect()
```

## Mask more names

Passwords, tokens, API keys, `Authorization`, cookies and the like are always masked, before anything is stored. Add the names that only your app has:

```kotlin
client.inspect(redact = setOf("X-Client-Id"))
```

A name counts in headers of requests and responses, JSON, forms and URLs. Case and punctuation don't matter: `x-client-id` and `xClientId` are the same name.

Inspectra judges by names. It can't recognise a secret in free text or in the path of a URL. Bodies other than JSON and forms have no names, so only their size is shown. Your app's own log needs rules of its own.

## OkHttp without Ktor

For Android apps, also through Retrofit. The libraries are `inspectra-okhttp` and `inspectra-okhttp-no-op`:

```kotlin
OkHttpClient.Builder()
    // the app's own interceptors
    .inspect()
    .build()
```

It shows a call as the app sees it: redirects and an `Authenticator`'s second try are part of it. Don't use it for a Ktor client on OkHttp, or its calls show twice.

## What doesn't show

- Calls sent before `inspect()`.
- Calls of another client. Each one needs its own `inspect()`, also a copy made with `client.config { }`.
- The content of streamed uploads, server-sent events and WebSockets.

## Use it

- **The button** opens the hub, which says what each tool has: "15 calls, 4 with problems". The button itself counts the problems too, and says `MOCK` while a mock is on, or `PLAY` while a collection is played back.
- **Hide the button** by dragging it to the bottom middle, or in the settings. It comes back after 10 seconds, or when the app is opened again. On Android it can also stay off until you turn it on: hold the app's icon and choose "Inspectra".
- **Find a call** by its URL, status, headers, bodies or error. `4xx` finds all client errors.
- **Copy** a value by tapping it, and a whole part with the icon in its title. "Copy as cURL" is in the menu.
- **Select** several calls: hold one, then tick more, also across searches. "Mock" makes a mock of each.

## Answer calls without the server

Open a call and choose "Mock", or press "New mock" in the Mocking tool:

- **Which call:** a path such as `/v1/users` fits every server. `*` stands for any text, and a query counts only if you write one. The editor says which of the recorded calls it fits.
- **What the app gets:** pick a situation (empty list, server error, signed out, no connection, timeout), or type any status from 200 to 999, a delay, headers and a body.
- **The body** can be changed as fields or as JSON. Both show the same text.

The first mock from the top that is on and fits answers, and "Used 3 times" says how often it did. Hold a mock to copy or delete it. Live connections such as WebSockets are never mocked.

Mocks stay on after a restart. The button then says `MOCK`, and "All off" in the Mocking tool switches them off. They are saved on the device as you typed them, so keep real secrets out of them.

## Share calls

Share one call, one part of it, the selected ones, or all that are shown:

| Format | For |
| --- | --- |
| Markdown, plain text | Reading it in a chat, GitHub or Jira. Choose which parts go in |
| cURL | Running it again in a terminal |
| HAR | Proxyman, Charles and the developer tools of browsers |
| Collection | [A file for Inspectra](COLLECTION-FORMAT.md) |

Passwords and tokens were masked before they were stored, so no file has them. What looks personal, such as an email address, is hidden too, and the sheet lists it so that you can show it. Inspectra judges by the name of a field, so look at the preview before you send something outside of the team.

**Report a problem** (in the menu of a call) writes a report with what happened, what you expected, the app, the phone and the calls before it, and adds these calls as a collection.

## Keep calls in collections

A collection is a named set of calls that stays on the phone, such as the ones of a sprint or a feature. It is the "Collections" tab of Network, and it shows in Mocking too.

- **Save** an open call, the selected ones, or all that are shown. Of calls with the same path and status, one example is enough unless you want all. `/menu/1` and `/menu/2` count as the same path.
- **Collect while I use the app** adds each new path and status by itself. One collection at a time can do that.
- **Edit** a saved call to keep the answer you need, or write one yourself before the backend has it. The original stays, so you can go back to it.
- **Select** calls to group, copy, mock, share or remove them. Deleting can be undone.
- **Import** reads a collection or a HAR file, from Inspectra, Proxyman or a browser. You see what is new and decide what happens with calls that you have already. Secrets in it are masked first.

"Share" in Mocking writes your mocks to the same kind of file, as a backup or for a teammate. They arrive switched off.

Only what you save is written to the phone. Secrets are masked before that, and it isn't part of a backup.

## Play back a collection

Turn on "Play back" in a collection, or its switch in Mocking, and the app gets the saved answers instead of the server's. So you see a teammate's bug on your own phone, or show the app while the server is down.

- **Mocks go first,** then the collection, then the server. A call that isn't in the collection goes to the server.
- **Method and path have to be the same.** When several calls fit, the same server, then the same query, then the same body decide, and after that the newest. So save every page of a list that the app loads page by page: otherwise each page gets the answer of the one you have.
- **An answer with hidden values comes from the server,** and the collection says which ones these are. The app would take `•••` for its real token. "Play back anyway" in the menu of such a call changes that.

It stays on after a restart. The button says `PLAY`, and Network and Mocking show which collection it is, with "Stop" next to it.

## Compare two calls

"Compare" in the menu of a call finds the other one by itself: for a failed call the newest that worked, otherwise the one before it. Pick another with "Change", or select two calls in the list.

- **The answer comes first:** what became of the status, how many things the app sent differently, and which of these the error names. That is a hint from the names in the error, not a proof.
- **Changes** are told by name. Items of a list are found by their id, so one new item doesn't make all the others look different. **JSON, line by line** shows the same as Git would.
- **What changes with every call is left out,** such as dates, request ids and trace ids. Tap a change to leave out one more, for that endpoint.
- A value that is masked in both calls may have changed. Inspectra says so, because it can't tell.

"Share" sends the changes as Markdown, without secrets and without what looks personal.

## Check the store build

```bash
python3 scripts/store-check.py absent path/to/release.apk
```

It accepts the empty library and fails on everything else of Inspectra, and when there is nothing to check. It searches for class names, so give it a build without R8 minification, or R8's `mapping.txt`. Run it with `present` on a debug build too, to prove that it can find something.
