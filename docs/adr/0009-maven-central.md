# 0009: Releases go to Maven Central

Status: accepted. Date: 2 January 2027. Replaces GitHub Packages, which wants a token from every app that uses a library.

## Decision

- **Maven Central only.** Nearly every project already uses it, so an app needs no repository and no token.
- **No snapshots:** they need an extra repository. Early versions are numbered, such as `0.1.0-alpha01`.
- **One version for all libraries,** in `gradle.properties`.
- **A tag publishes, or the workflow started by hand with "publish",** after the same checks as a pull request. By hand, the workflow makes the tag, for whoever may start workflows but not push tags. The iOS tests stay by hand, before the tag.
- **From one Linux machine.** It can build the iOS libraries because nothing here uses cinterop or CocoaPods.
- **The plugin** is `com.vanniktech.maven.publish`. Gradle has no support of its own for Maven Central's upload, and this one knows Kotlin Multiplatform.
- **A rehearsal:** run by hand without "publish", the workflow uploads everything for Maven Central's own checks without publishing.

## Consequences

- A published version stays for good. A mistake needs a new version.
- Four secrets, which only the repository's owner can set: [how](../RELEASE.md).
- Publishing to your own machine (`publishToMavenLocal`) needs no key.
- [The first rehearsal](https://github.com/muhrafitriandi/inspectra-kmp/actions/runs/53265770610) signed and uploaded all 24 publications.
