import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ktlint)
}

val ktlintVersion = libs.versions.ktlint.asProvider().get()

allprojects {
    // Not the sample: a store build of it must not hold this name.
    if (!path.startsWith(":sample")) group = "io.github.muhrafitriandi.inspectra"
    version = "0.1.0-SNAPSHOT"
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    configure<KtlintExtension> { version = ktlintVersion }
}
