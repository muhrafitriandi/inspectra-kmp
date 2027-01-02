plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    `maven-publish`
}

// For release builds: the same function as in inspectra-okhttp, empty. It must never depend on another Inspectra library.
kotlin {
    explicitApi()
    android {
        namespace = "io.github.muhrafitriandi.inspectra.okhttp.noop"
        compileSdk = 37
        minSdk = 24
    }
    sourceSets.androidMain.dependencies { api(libs.okhttp) }
}
