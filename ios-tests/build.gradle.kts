plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// Test only, never published: XCUITest needs an app to run against, and this is the Kotlin half of it.
kotlin {
    compilerOptions { optIn.add("io.github.muhrafitriandi.inspectra.core.InternalInspectraApi") }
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
