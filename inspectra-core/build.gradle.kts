plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.maven.publish)
}

kotlin {
    explicitApi()
    compilerOptions { optIn.add("io.github.muhrafitriandi.inspectra.core.InternalInspectraApi") }
    android {
        namespace = "io.github.muhrafitriandi.inspectra.core"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            // Part of the tool contract: a tool draws itself, and an environment has a colour.
            api(libs.compose.runtime)
            api(libs.compose.ui)
            api(libs.coroutines.core)
            implementation(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotest.property)
            implementation(libs.coroutines.test)
        }
    }
}
