plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    android {
        namespace = "consumer"
        compileSdk = 37
        minSdk = 24
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        val version = "0.1.0-SNAPSHOT"
        commonMain.dependencies {
            implementation("io.github.muhrafitriandi.inspectra:inspectra:$version")
            implementation("io.github.muhrafitriandi.inspectra:inspectra-network-ktor:$version")
        }
        androidMain.dependencies { implementation("io.github.muhrafitriandi.inspectra:inspectra-network-okhttp:$version") }
    }
}
