plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}
android {
    namespace = "dev.host.android"
    compileSdk = 37
    defaultConfig {
        applicationId = "dev.host.android"
        minSdk = 24
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Not minified on purpose: the proof must not depend on R8 removing anything.
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies {
    implementation(project(":host-shared"))
    implementation(libs.activity.compose)
    debugImplementation(project(":toolkit"))
    // Only with -Pinspectra.leak=true: the release check must fail then (its positive control).
    if (providers.gradleProperty("inspectra.leak").orNull == "true") releaseImplementation(project(":toolkit"))
    androidTestImplementation(libs.test.core)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.uiautomator)
}
