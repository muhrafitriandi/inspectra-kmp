# Inspectra

A library that adds an in-app toolbox for developers and testers of Kotlin Multiplatform apps (Android and iOS) to an app: a floating button opens a panel with tools. It is made for internal builds, and comes with a check that your store build doesn't contain it.

**Status:** the first tool, a network inspector for Ktor, works. Nothing is published yet. Next is API mocking.

- [Add it to an app](docs/SETUP.md)
- [Plan](docs/PLAN.md): feasibility, architecture, roadmap
- [Decisions](docs/adr/README.md) and their evidence

| Folder | What it is |
| --- | --- |
| `inspectra-core` | What a tool needs: the contract, the environment, redaction |
| `inspectra` | The floating button and the panel |
| `inspectra-network` | The network inspector: what it keeps, and its screens |
| `inspectra-network-ktor` | Feeds it from a Ktor client |
| `ios-tests` | The bare app that the iOS UI tests need to run against. Never published |
| `scripts/store-check.py` | Fails when a build contains Inspectra |

Check everything that doesn't need a device:

```bash
./gradlew ktlintCheck testAndroidHostTest
```

Pull requests run the shared and Android tests. The iOS tests run only by hand, because Mac minutes are expensive: run the **iOS** workflow in the Actions tab on your branch before you merge a change to iOS or shared code.
