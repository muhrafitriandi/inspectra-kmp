# Add Inspectra to an app

The snapshot `0.1.0-SNAPSHOT` is on GitHub Packages, which wants a token even for a public library:

1. Create a [classic personal access token](https://github.com/settings/tokens) with only `read:packages`. Put it in `~/.gradle/gradle.properties`, never in the project. CI gets the same two values as `ORG_GRADLE_PROJECT_InspectraUsername` and `ORG_GRADLE_PROJECT_InspectraPassword`:

   ```properties
   InspectraUsername=your-github-name
   InspectraPassword=the-token
   ```

2. Add the repository in the project's `settings.gradle.kts`:

   ```kotlin
   dependencyResolutionManagement {
       repositories {
           maven("https://maven.pkg.github.com/muhrafitriandi/inspectra-kmp") {
               name = "Inspectra"
               credentials(PasswordCredentials::class)
               content { includeGroup("io.github.muhrafitriandi.inspectra") }
           }
       }
   }
   ```

To try a change of your own instead, run `./gradlew publishToMavenLocal` here and use `mavenLocal()`. The iOS targets are `iosArm64` and `iosSimulatorArm64`. Apps need Kotlin 2.4 or newer.

Three rules keep Inspectra out of store builds:
1. Shared code never mentions Inspectra.
2. All Inspectra code is in one folder that only internal builds compile.
3. CI checks the store build.

## Android

1. Add the dependency to internal build types or flavors only:

   ```kotlin
   debugImplementation("io.github.muhrafitriandi.inspectra:inspectra:0.1.0-SNAPSHOT")
   "uatImplementation"("io.github.muhrafitriandi.inspectra:inspectra:0.1.0-SNAPSHOT")
   ```

2. Give internal and store builds a folder each, with the same function in both:

   ```kotlin
   android.sourceSets {
       getByName("debug").kotlin.directories.add("src/internal/kotlin")
       getByName("uat").kotlin.directories.add("src/internal/kotlin")
       getByName("release").kotlin.directories.add("src/store/kotlin")
   }
   ```

   ```kotlin
   // src/internal/kotlin/DevTools.kt
   fun startDevTools(application: Application) = Inspectra.start(
       application = application,
       environment = InspectraEnvironment(name = "UAT", color = Color(0xFFFF9800), isProduction = false),
       tools = listOf(…),
   )

   // src/store/kotlin/DevTools.kt
   fun startDevTools(application: Application) = Unit
   ```

3. Call `startDevTools(this)` in `Application.onCreate`.

A dialog covers the button. Long-press the app's icon and choose "Inspectra" instead (Android 7.1 and later).

## iOS

1. In the module that builds the framework, add Inspectra and its folder only when a Gradle property asks for it. If the property is missing, Inspectra is left out:

   ```kotlin
   val internalBuild = providers.gradleProperty("inspectra.enabled").orNull == "true"

   kotlin.sourceSets.iosMain {
       kotlin.srcDir(if (internalBuild) "src/internal/kotlin" else "src/store/kotlin")
       dependencies {
           if (internalBuild) implementation("io.github.muhrafitriandi.inspectra:inspectra:0.1.0-SNAPSHOT")
       }
   }
   ```

2. Set `INSPECTRA_ENABLED = YES` in the internal Xcode configurations only, and pass it on in the build phase that runs Gradle:

   ```bash
   if [ "$INSPECTRA_ENABLED" = YES ]; then enabled=true; else enabled=false; fi
   ./gradlew :shared:embedAndSignAppleFrameworkForXcode -Pinspectra.enabled=$enabled
   ```

3. Call `startDevTools()` in the `init` of the SwiftUI `App`, or in the app delegate.

## Show network calls

For apps that use Ktor 3.2 or newer.

1. Let shared code take extra configuration for its client. It doesn't need to know what that is for:

   ```kotlin
   fun createHttpClient(extra: HttpClientConfig<*>.() -> Unit = {}) = HttpClient {
       // the app's own plugins
       extra()
   }
   ```

2. Add `io.github.muhrafitriandi.inspectra:inspectra-network-ktor:0.1.0-SNAPSHOT` next to the `inspectra` dependency, for internal builds only.
3. In the folder that only internal builds compile:

   ```kotlin
   private val network = NetworkTool(Redaction.Default.withNames("nationalId"))

   fun HttpClientConfig<*>.devTools() = inspect(network)

   // and in Inspectra.start: tools = listOf(network)
   ```

4. In the folder for store builds, `fun HttpClientConfig<*>.devTools() = Unit`.
5. Create the client with `createHttpClient { devTools() }`.

The list shows every attempt, also retries, redirects and token refreshes. Secrets are masked before a call is stored, by their names: add the names your app uses. Bodies other than JSON and forms have no names, so only their size is shown. `NetworkTool(showOtherText = true)` shows HTML, XML and plain text too.

### OkHttp without Ktor

For Android apps that use OkHttp 4.12 or newer, also through Retrofit. Add `io.github.muhrafitriandi.inspectra:inspectra-network-okhttp:0.1.0-SNAPSHOT` for internal builds only, and in their folder:

```kotlin
fun OkHttpClient.Builder.devTools() = inspect(network)
```

Call it last, after the app's own interceptors. It shows a call as the app sees it: redirects and an `Authenticator`'s second try are part of it. Don't use it for a Ktor client on OkHttp, or its calls show twice.

### What doesn't show

The content of streamed uploads, server-sent events and WebSockets, and calls that don't go through a client with `inspect`, such as images loaded by another library.

## Answer calls without the server

```kotlin
private val mocking = MockingTool()
private val network = NetworkTool(mocking = mocking)

// and in Inspectra.start: tools = listOf(network, mocking)
```

Nothing else changes: the same `inspect(network)` lets mocks answer. Without `mocking` in the list of tools, they stay off.

Open a call and choose "Mock this call", or write a mock in the Mocking tool. In its URL, `*` stands for any text, and a query counts only if you write one. The first mock from the top that is on and fits answers, with a response, "no connection" or a timeout, after a delay if you like.

Mocks stay on after a restart. The button then says `MOCK`, and "Clear all" switches them all off. They are saved on the device as you typed them, so keep real secrets out of them.

## Check the store build

```bash
python3 scripts/store-check.py absent path/to/release.apk
```

It fails when it finds Inspectra, and when there is nothing to check. It searches for class names, so give it a build without R8 minification, or R8's `mapping.txt`. Run it with `present` on an internal build too, to prove that it can find something.

## Production data

An internal build may talk to production. Set `isProduction = true` there: only tools that just look will run. Allow another one by name:

```kotlin
Inspectra.start(…, allowInProduction = setOf(mocking))
```

## Write a tool

Implement `InspectraTool`: an id, a title, a risk, a screen and `clear()`. A tool that changes what the app experiences also has a `buttonNote`, and does nothing before `start`. Mask what you store with `Redaction`:

```kotlin
val redaction = Redaction.Default
    .withNames("nationalId")              // exactly this name, in any spelling
    .withNamesContaining("account")       // also bankAccountNumber
    .showing("nextPageToken")             // not a secret, although it says token
```

If the tool has screens of its own, `ToolBackHandler { … }` makes Back go through them first.

Redaction judges by names. It can't recognise a secret in free text or in the path of a URL. Links in text are masked with `urlsIn`.

## Your own way in

Pass `showButton = false` and call `Inspectra.open()`, for example from a shake or a menu item. In UI tests, don't start Inspectra at all.
