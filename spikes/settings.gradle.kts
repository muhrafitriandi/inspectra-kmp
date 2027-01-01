// Phase 0 proofs: throwaway code, its own build. Nothing here becomes part of Inspectra.
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "inspectra-spikes"
include(":toolkit", ":host-shared", ":host-android", ":host-ios")
