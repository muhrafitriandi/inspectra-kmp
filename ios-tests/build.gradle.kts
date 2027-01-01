plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// Test only, never published: XCUITest needs an app to run against, and this is the Kotlin half of it.
kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "TestHostKit"
            isStatic = true
        }
    }
    sourceSets.iosMain.dependencies {
        implementation(project(":inspectra"))
        implementation(libs.compose.foundation)
        implementation(libs.compose.material3)
    }
}
