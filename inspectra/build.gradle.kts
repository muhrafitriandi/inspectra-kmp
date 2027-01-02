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
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
        androidMain.dependencies { implementation(libs.activity.compose) }
        // Needs a screen, so not the host: the Android device tests and the iOS simulator run these.
        val uiTest = "src/uiTest/kotlin"
        iosTest {
            kotlin.srcDir(uiTest)
            dependencies { implementation(libs.compose.ui.test) }
        }
        getByName("androidDeviceTest").kotlin.srcDir(uiTest)
        getByName("androidDeviceTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.compose.ui.test)
            implementation(libs.compose.ui.test.manifest)
            implementation(libs.test.core)
            implementation(libs.test.junit)
            implementation(libs.test.runner)
            implementation(libs.uiautomator)
        }
    }
}
