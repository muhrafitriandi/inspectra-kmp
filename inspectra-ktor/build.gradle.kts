plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
}

kotlin {
    explicitApi()
    compilerOptions { optIn.add("io.github.muhrafitriandi.inspectra.core.InternalInspectraApi") }
    android {
        namespace = "io.github.muhrafitriandi.inspectra.ktor"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
        withDeviceTest { instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            implementation(project(":inspectra"))
            implementation(project(":inspectra-network"))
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
        getByName("androidDeviceTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.okhttp)
            implementation(libs.coroutines.core)
            implementation(libs.test.runner)
        }
        iosTest.dependencies { implementation(libs.ktor.client.darwin) }
    }
}
