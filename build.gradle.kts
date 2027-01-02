import com.vanniktech.maven.publish.MavenPublishBaseExtension
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.maven.publish) apply false
    alias(libs.plugins.ktlint)
}

val ktlintVersion = libs.versions.ktlint.asProvider().get()

allprojects {
    group = "io.github.muhrafitriandi.inspectra"
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    configure<KtlintExtension> { version = ktlintVersion }
    // A test on a CI machine can only explain itself through the log.
    tasks.withType<AbstractTestTask>().configureEach { testLogging.exceptionFormat = TestExceptionFormat.FULL }
    // Not for metadata: there the compiler warns that Compose brings some AndroidX libraries twice, which no code here can change.
    tasks.withType<KotlinCompilationTask<*>>().matching { !it.name.endsWith("KotlinMetadata") }.configureEach {
        compilerOptions.allWarningsAsErrors = true
    }
    plugins.withId("com.vanniktech.maven.publish") {
        configure<MavenPublishBaseExtension> {
            // By .github/workflows/release.yml, which passes the account and the key.
            publishToMavenCentral()
            // Without a key you can still publish to your own machine. Maven Central refuses what isn't signed.
            if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()
            pom {
                name = project.name
                description = "An in-app toolbox for developers and testers of Kotlin Multiplatform apps"
                url = "https://github.com/muhrafitriandi/inspectra-kmp"
                licenses {
                    license {
                        name = "Apache-2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                    }
                }
                developers {
                    developer {
                        id = "muhrafitriandi"
                        name = "muhrafitriandi"
                        url = "https://github.com/muhrafitriandi"
                    }
                }
                scm {
                    url = "https://github.com/muhrafitriandi/inspectra-kmp"
                    connection = "scm:git:https://github.com/muhrafitriandi/inspectra-kmp.git"
                    developerConnection = "scm:git:https://github.com/muhrafitriandi/inspectra-kmp.git"
                }
            }
        }
    }
}
