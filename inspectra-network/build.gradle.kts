plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
    `maven-publish`
}

kotlin {
    explicitApi()
    compilerOptions { optIn.add("io.github.muhrafitriandi.inspectra.core.InternalInspectraApi") }
    android {
        namespace = "io.github.muhrafitriandi.inspectra.network"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":inspectra-core"))
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.kotest.property)
        }
    }
}
