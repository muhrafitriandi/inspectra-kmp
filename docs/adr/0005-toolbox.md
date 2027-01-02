# 0005: The toolbox's shape

Status: accepted. Date: 1 January 2027. [0008](0008-simple-integration.md) changed its API, its module names and its rules for production.

## Decision

- **Name:** everything is under `io.github.muhrafitriandi.inspectra`. Maven Central accepts that prefix for the GitHub account.
- **Two modules:** `inspectra-core` (what a tool needs) and `inspectra` (button and panel). Tools depend only on the core.
- **A tool** has an id, a title, a risk, a screen and `clear()`. Without start or stop: a tool works while its screen is open.
- **No sample app.** This repository is a library. Android UI tests run inside the library. Apple runs UI tests only against an app, so `ios-tests` has a bare one.
- **Production** is a setting of the environment and has no default. There, tools that simulate or modify are listed as "Off in production", unless the app allows one in `allowInProduction`.
- **Mistakes in the setup fail at once:** starting twice, two tools with one id, allowing a tool that isn't in the list.
- **Redaction judges by name** and knows no formats besides JSON, queries and URLs. JSON it can't read comes back as null, so that the caller shows its size instead of its text. A bare word or string counts as unreadable: it could be the token itself.
- **Material 3 is 1.9.0**, the newest stable version that doesn't ask for a newer Compose. An app with a newer one keeps its own.

## Consequences

- Looking at calls and mocking them are two tools, so that one of them can run in production ([0006](0006-network-inspector.md)).
- An R8-minified store build needs `mapping.txt` for the store check.
- The Android shortcut stays on the app's icon after an update to a build without Inspectra, if both have the same application id. It then can't open anything. Internal builds should have an id of their own, or the app should be reinstalled.
