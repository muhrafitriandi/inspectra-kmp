plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
}
// The host app's shared code. It must never mention Inspectra.
kotlin {
    android { namespace = "dev.host.shared"; compileSdk = 37; minSdk = 24 }
    iosArm64()
    iosSimulatorArm64()
    sourceSets.commonMain.dependencies {
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.ui)
        implementation(libs.compose.material3)
    }
}
