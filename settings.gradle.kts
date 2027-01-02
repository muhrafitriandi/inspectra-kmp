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
}
rootProject.name = "inspectra"

include(":inspectra-core", ":inspectra", ":inspectra-network", ":inspectra-network-ktor", ":inspectra-network-okhttp")

// Test only: the app that the iOS UI tests need to run against.
include(":ios-tests")
