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
    plugins.withId("maven-publish") {
        configure<PublishingExtension> {
            // By .github/workflows/publish.yml, which passes the name and the password.
            repositories.maven("https://maven.pkg.github.com/muhrafitriandi/inspectra-kmp") {
                name = "GitHubPackages"
                credentials(PasswordCredentials::class)
            }
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name = artifactId
                    description = "An in-app toolbox for developers and testers of Kotlin Multiplatform apps"
                    url = "https://github.com/muhrafitriandi/inspectra-kmp"
                    licenses {
                        license {
                            name = "Apache-2.0"
                            url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                        }
                    }
                    developers { developer { id = "muhrafitriandi" } }
                    scm { url = "https://github.com/muhrafitriandi/inspectra-kmp" }
                }
            }
        }
    }
}
