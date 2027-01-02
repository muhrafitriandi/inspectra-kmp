import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint)
}

val ktlintVersion = libs.versions.ktlint.asProvider().get()

allprojects {
    group = "io.github.muhrafitriandi.inspectra"
    version = "0.1.0-SNAPSHOT"
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    configure<KtlintExtension> { version = ktlintVersion }
    // A test on a CI machine can only explain itself through the log.
    tasks.withType<AbstractTestTask>().configureEach { testLogging.exceptionFormat = TestExceptionFormat.FULL }
    // Not for metadata: there the compiler warns that Compose brings some AndroidX libraries twice, which no code here can change.
    tasks.withType<KotlinCompilationTask<*>>().matching { !it.name.endsWith("KotlinMetadata") }.configureEach {
        compilerOptions.allWarningsAsErrors = true
    }
}
