plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
}

// Android only: OkHttp doesn't run on iOS.
kotlin {
    explicitApi()
    compilerOptions { optIn.add("io.github.muhrafitriandi.inspectra.core.InternalInspectraApi") }
    android {
        namespace = "io.github.muhrafitriandi.inspectra.okhttp"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
    }
    sourceSets {
        androidMain.dependencies {
            implementation(project(":inspectra"))
            implementation(project(":inspectra-network"))
            api(libs.okhttp)
            implementation(libs.coroutines.core)
        }
        getByName("androidHostTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.core)
            implementation(libs.okhttp.sse)
            implementation(libs.okhttp.mockwebserver)
        }
    }
}
