pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
    // To test with another Ktor than the lowest: -Pinspectra.ktor=3.6.2
    providers.gradleProperty("inspectra.ktor").orNull?.let { ktor ->
        versionCatalogs { create("libs") { version("ktor", ktor) } }
    }
}
rootProject.name = "inspectra"

include(":inspectra-core", ":inspectra", ":inspectra-network")
include(":inspectra-ktor", ":inspectra-ktor-no-op", ":inspectra-okhttp", ":inspectra-okhttp-no-op")

// Test only: the app that the iOS UI tests need to run against.
include(":ios-tests")
