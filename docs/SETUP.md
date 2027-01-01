# Add Inspectra to an app

Inspectra isn't on Maven Central yet. To use it from another project on your computer, publish it there:

```bash
./gradlew publishToMavenLocal
```

Then add `mavenLocal()` to the repositories in that project's `settings.gradle.kts`. The version is `0.1.0-SNAPSHOT`. The iOS targets are `iosArm64` and `iosSimulatorArm64`.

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
