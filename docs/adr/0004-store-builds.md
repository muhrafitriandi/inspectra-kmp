# 0004: Store builds leave Inspectra out at build time

Status: accepted. Date: 1 January 2027.

## Decision

- **Android:** the app module adds Inspectra per variant (`debugImplementation` in the spike).
- **iOS:** the framework module adds it, and swaps one source folder, only when `-Pinspectra.enabled=true`. Without the property it is left out.
- Shared code never mentions Inspectra. CI searches the built files and fails on any mention.

## Evidence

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
- Not tested: a signed store archive, and release-type internal builds (SIT, UAT) on Android, which use the same mechanism with another variant.
