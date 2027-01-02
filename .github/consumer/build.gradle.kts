plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    android {
        namespace = "consumer"
        compileSdk = 37
        minSdk = 24
        withJava()
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        // The same code has to compile with both: -Pinspectra.noop=true takes what a release build gets.
        val noop = if (providers.gradleProperty("inspectra.noop").orNull == "true") "-no-op" else ""
        fun inspectra(name: String) = "io.github.muhrafitriandi.inspectra:inspectra-$name$noop:0.1.0-SNAPSHOT"
        androidMain.dependencies {
            implementation(inspectra("ktor"))
            implementation(inspectra("okhttp"))
        }
        iosMain.dependencies { implementation(inspectra("ktor")) }
    }
}
