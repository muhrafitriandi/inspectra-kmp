// Not part of the library: stands in for an app that uses the published artifacts. See workflows/publish.yml.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    versionCatalogs { create("libs") { from(files("../../gradle/libs.versions.toml")) } }
    repositories {
        google()
        mavenCentral()
        // To try it with what publishToMavenLocal made: -Pinspectra.local=true
        if (providers.gradleProperty("inspectra.local").orNull == "true") {
            mavenLocal()
        } else {
            maven("https://maven.pkg.github.com/muhrafitriandi/inspectra-kmp") {
                name = "GitHubPackages"
                credentials(PasswordCredentials::class)
                content { includeGroup("io.github.muhrafitriandi.inspectra") }
            }
        }
    }
}
rootProject.name = "consumer"
