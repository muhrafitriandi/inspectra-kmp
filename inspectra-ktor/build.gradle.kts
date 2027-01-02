plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    `maven-publish`
}

kotlin {
    explicitApi()
    compilerOptions { optIn.add("io.github.muhrafitriandi.inspectra.core.InternalInspectraApi") }
    android {
        namespace = "io.github.muhrafitriandi.inspectra.network.ktor"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":inspectra-network"))
            // A host needs 3.2 or newer.
            api(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.auth)
            implementation(libs.ktor.client.encoding)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.server.cio)
            implementation(libs.ktor.server.sse)
            implementation(libs.ktor.server.websockets)
        }
        getByName("androidHostTest").dependencies { implementation(libs.ktor.client.okhttp) }
        iosTest.dependencies { implementation(libs.ktor.client.darwin) }
    }
}
