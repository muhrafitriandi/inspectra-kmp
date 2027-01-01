# Inspectra

An in-app toolbox for developers and testers of Kotlin Multiplatform apps (Android and iOS): a floating button opens a panel with tools. It is made for internal builds, and CI proves that store builds don't contain it.

**Status: the foundation is there, the tools aren't.** Nothing is published yet. Next is the network inspector with API mocking.

- [Set it up, and run the sample](docs/SETUP.md)
- [Plan](docs/PLAN.md): feasibility, architecture, roadmap
- [Decisions](docs/adr/README.md) and their evidence

| Folder | What it is |
| --- | --- |
| `inspectra-core` | What a tool needs: the contract, the environment, redaction |
| `inspectra` | The floating button and the panel |
| `sample` | An app with Compose, SwiftUI and XML screens |
| `scripts/store-check.py` | Fails when a build contains Inspectra |

Check everything that doesn't need a device:

```bash
./gradlew ktlintCheck testAndroidHostTest
```
