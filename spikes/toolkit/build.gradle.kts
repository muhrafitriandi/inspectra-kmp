plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
}
kotlin {
    android {
        namespace = "dev.inspectra.spike"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
    }
    iosArm64()
    iosSimulatorArm64()
    compilerOptions { optIn.add("io.ktor.utils.io.InternalAPI") }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies { implementation(libs.activity.compose) }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.auth)
            implementation(libs.ktor.server.cio)
        }
        getByName("androidHostTest").dependencies { implementation(libs.ktor.client.okhttp) }
        iosTest.dependencies { implementation(libs.ktor.client.darwin) }
    }
}
