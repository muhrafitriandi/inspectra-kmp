# 0004: Store builds leave Inspectra out at build time

Status: replaced by [0008](0008-simple-integration.md). Date: 1 January 2027.

## Decision

- **Android:** the app module adds Inspectra per variant (`debugImplementation` in the spike).
- **iOS:** the framework module adds it, and swaps one source folder, only when `-Pinspectra.enabled=true`. Without the property it is left out.
- Shared code never mentions Inspectra. CI searches the built files and fails on any mention.

## Evidence

From Phase 0:

| Build | Mentions of Inspectra |
| --- | --- |
| Android debug APK | 97 |
| Android release APK, not minified | **0** |
| Android release APK with a deliberate leak | 57: the check catches it |
| iOS release framework, without the property | **0** |
| iOS release framework, with the property | 277: the check catches it |
| iOS app, `Internal` configuration in Xcode | 351 |
| iOS app, `Store` configuration in Xcode | **0** |

## Consequences

- Xcode writes booleans as `YES`. The build script must translate that to `true`. When it didn't, the app was built without Inspectra: the safe direction.
- The check must fail on a missing or empty file. An early version passed on one.
- It is a text search for the package name. It proves our own code is absent, not that every library Inspectra pulls in is.
- **Phase 1 added** a release-type `uat` build that does contain Inspectra, checked with the sample app that this repository had until Phase 1 was merged (`74923f6`). The check itself is tested on every pull request; using it on a store build is up to each app.
- Not tested: a signed store archive.
