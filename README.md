# Inspectra

A library that adds an in-app toolbox for developers and testers of Kotlin Multiplatform apps (Android and iOS) to an app: a floating button opens a panel with tools. Debug builds get the toolbox, release builds get an empty function.

**Status:** two tools work: a network inspector and API mocking, for Ktor and OkHttp. Calls can be shared, kept in collections, compared and played back. The first version, `0.1.0-alpha01`, is on Maven Central and has only the inspector and mocking. It hasn't been tried in a real app or on a real iPhone yet.

- [Add it to an app](docs/SETUP.md)
- [Plan](docs/PLAN.md): feasibility, architecture, roadmap
- [Release a version](docs/RELEASE.md)
- [Decisions](docs/adr/README.md) and their evidence

| Folder | What it is |
| --- | --- |
| `inspectra-core` | What a tool needs: the contract, redaction and the parts its screens are made of |
| `inspectra` | The floating button and the panel with its hub |
| `inspectra-network` | The network inspector and API mocking, with their screens |
| `inspectra-ktor`, `inspectra-okhttp` | What an app adds to debug builds. OkHttp is for Android only |
| `inspectra-ktor-no-op`, `inspectra-okhttp-no-op` | What an app adds to release builds: the same function, empty |
| `ios-tests` | The bare app that the iOS UI tests need to run against. Never published |
| `.github/consumer` | Stands in for an app: the same code must compile with the real libraries and with the no-ops |
| `scripts/store-check.py` | Fails when a build contains more of Inspectra than the no-op |

Check everything that doesn't need a device:

```bash
./gradlew ktlintCheck testAndroidHostTest
```

Pull requests run the shared and Android tests. The iOS tests run only by hand, because Mac minutes are expensive: run the **iOS** workflow in the Actions tab on your branch before you merge a change to iOS or shared code.

## Licence

[Apache 2.0](LICENSE)
