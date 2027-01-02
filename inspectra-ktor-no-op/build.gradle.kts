plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
}

// For release builds: the same function as in inspectra-ktor, empty. It must never depend on another Inspectra library.
kotlin {
    explicitApi()
    android {
        namespace = "io.github.muhrafitriandi.inspectra.ktor.noop"
        compileSdk = 37
        minSdk = 24
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets.commonMain.dependencies { api(libs.ktor.client.core) }
}
