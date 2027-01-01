# Add Inspectra to an app

Not published yet, so today this describes the sample in this repository. The steps are the same for any Kotlin Multiplatform app.

Three rules keep Inspectra out of store builds:
1. Shared code never mentions Inspectra.
2. All Inspectra code is in one folder that only internal builds compile.
3. CI checks the store build.

## Android

1. Add the dependency to internal build types or flavors only:

   ```kotlin
   debugImplementation("io.github.muhrafitriandi.inspectra:inspectra:<version>")
   "uatImplementation"("io.github.muhrafitriandi.inspectra:inspectra:<version>")
   ```

2. Give internal and store builds a folder each, with the same function in both ([build file](../sample/android/build.gradle.kts)):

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

1. In the module that builds the framework, add Inspectra and its folder only when a Gradle property asks for it ([build file](../sample/ios/build.gradle.kts)). If the property is missing, Inspectra is left out.
2. Set `INSPECTRA_ENABLED = YES` in the internal Xcode configurations only, and pass it on in the build phase that runs Gradle ([project.yml](../sample/ios-app/project.yml)):

   ```bash
   if [ "$INSPECTRA_ENABLED" = YES ]; then enabled=true; else enabled=false; fi
   ./gradlew :shared:embedAndSignAppleFrameworkForXcode -Pinspectra.enabled=$enabled
   ```

3. Call `startDevTools()` in the `init` of the SwiftUI `App`, or in the app delegate.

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

Implement `InspectraTool`: an id, a title, a risk, a screen and `clear()`. Mask what you store with `Redaction`:

```kotlin
val redaction = Redaction.Default
    .withNames("nationalId")              // exactly this name, in any spelling
    .withNamesContaining("account")       // also bankAccountNumber
    .showing("nextPageToken")             // not a secret, although it says token
```

It judges by names. It can't recognise a secret in free text or in the path of a URL.

## Your own way in

Pass `showButton = false` and call `Inspectra.open()`, for example from a shake or a menu item. In UI tests, don't start Inspectra at all.

## Run the sample

Android:

```bash
./gradlew :sample:android:installDebug
```

iOS, on a Mac with Xcode and [XcodeGen](https://github.com/yonaskolb/XcodeGen):

```bash
cd sample/ios-app && xcodegen generate && open Sample.xcodeproj
```
