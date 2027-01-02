# Inspectra

A library that adds an in-app toolbox for developers and testers of Kotlin Multiplatform apps (Android and iOS) to an app: a floating button opens a panel with tools. It is made for internal builds, and comes with a check that your store build doesn't contain it.

**Status:** two tools work: a network inspector and API mocking, for Ktor and OkHttp. The first snapshot goes to GitHub Packages.

- [Add it to an app](docs/SETUP.md)
- [Plan](docs/PLAN.md): feasibility, architecture, roadmap
- [Decisions](docs/adr/README.md) and their evidence

| Folder | What it is |
| --- | --- |
| `inspectra-core` | What a tool needs: the contract, the environment, redaction |
| `inspectra` | The floating button and the panel |
| `inspectra-network` | The network inspector and API mocking, with their screens |
| `inspectra-network-ktor` | Connects them to a Ktor client |
| `inspectra-network-okhttp` | Connects them to an OkHttp client, Android only |
| `ios-tests` | The bare app that the iOS UI tests need to run against. Never published |
| `.github/consumer` | Stands in for an app, to check what was published |
| `scripts/store-check.py` | Fails when a build contains Inspectra |

Check everything that doesn't need a device:

```bash
./gradlew ktlintCheck testAndroidHostTest
```

Pull requests run the shared and Android tests. The iOS tests run only by hand, because Mac minutes are expensive: run the **iOS** workflow in the Actions tab on your branch before you merge a change to iOS or shared code.

## Licence

[Apache 2.0](LICENSE)
