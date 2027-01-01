plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
}
// Left out unless the build asks for it: a configuration that forgets the property ships without Inspectra.
val withInspectra = providers.gradleProperty("inspectra.enabled").orNull == "true"

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { it.binaries.framework { baseName = "HostKit"; isStatic = true } }
    sourceSets.iosMain {
        kotlin.srcDir(if (withInspectra) "src/withInspectra/kotlin" else "src/withoutInspectra/kotlin")
        dependencies {
            implementation(project(":host-shared"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            if (withInspectra) implementation(project(":toolkit"))
        }
    }
}
