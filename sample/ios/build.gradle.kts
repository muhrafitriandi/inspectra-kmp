plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// Left out unless the build asks for it: a configuration that forgets the property ships without Inspectra.
val internalBuild = providers.gradleProperty("inspectra.enabled").orNull == "true"

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "SampleKit"
            isStatic = true
        }
    }
    sourceSets.iosMain {
        kotlin.srcDir(if (internalBuild) "src/internal/kotlin" else "src/store/kotlin")
        dependencies {
            implementation(project(":sample:shared"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            if (internalBuild) {
                implementation(project(":inspectra"))
                implementation(libs.compose.material3)
            }
        }
    }
}
