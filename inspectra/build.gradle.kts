plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
    `maven-publish`
}

kotlin {
    explicitApi()
    android {
        namespace = "io.github.muhrafitriandi.inspectra"
        compileSdk = 37
        minSdk = 24
        withHostTest { }
        withDeviceTest { instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":inspectra-core"))
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
        }
        commonTest.dependencies { implementation(kotlin("test")) }
        androidMain.dependencies { implementation(libs.activity.compose) }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.test.core)
            implementation(libs.test.junit)
            implementation(libs.test.runner)
            implementation(libs.uiautomator)
        }
    }
}
