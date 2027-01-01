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

include(":inspectra-core", ":inspectra")

// The sample: an app with Compose, SwiftUI and XML screens. Only its internal builds contain Inspectra.
include(":sample:shared", ":sample:android", ":sample:ios")
