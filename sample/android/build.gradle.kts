plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Only with -Pinspectra.leak=true: puts Inspectra into the store build on purpose, to prove that the check finds it.
val leak = providers.gradleProperty("inspectra.leak").orNull == "true"

android {
    namespace = "io.github.muhrafitriandi.sample"
    compileSdk = 37
    defaultConfig {
        applicationId = "io.github.muhrafitriandi.sample"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        // Not minified: R8 renames classes, and the store check searches for their names.
        release { isMinifyEnabled = false }
        // What testers get: a release build, for the internal track only.
        create("uat") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    sourceSets {
        getByName("debug").kotlin.directories.add("src/internal/kotlin")
        getByName("uat").kotlin.directories.add("src/internal/kotlin")
        getByName("release").kotlin.directories.add(if (leak) "src/internal/kotlin" else "src/store/kotlin")
    }
}

dependencies {
    implementation(project(":sample:shared"))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    debugImplementation(project(":inspectra"))
    "uatImplementation"(project(":inspectra"))
    if (leak) releaseImplementation(project(":inspectra"))
    androidTestImplementation(libs.test.core)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.uiautomator)
}
