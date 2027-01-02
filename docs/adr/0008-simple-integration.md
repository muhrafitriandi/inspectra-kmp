# 0008: One call starts everything, and release builds get a no-op

Status: accepted. Date: 2 January 2027. Replaces [0004](0004-store-builds.md), and the environment and production parts of [0005](0005-toolbox.md), [0006](0006-network-inspector.md) and [0007](0007-mocking.md). The whole design: [integration.md](../design/integration.md).

## Decision

- **`inspect()` is the public API.** The first call starts the button, the network inspector and mocking. Everything else needs the opt-in `InternalInspectraApi`.
- **Release builds get a no-op library** with the same function, empty. It depends on no other Inspectra library.
- **No environment.** Only the build decides whether Inspectra is there. Mocking can therefore run in a debug build that talks to production.
- **Ktor:** it hooks into the finished `HttpClient`, so shared code doesn't have to pass any configuration on.
- **Android:** a `ContentProvider` in Inspectra's own manifest remembers the `Application`.
- **Redaction:** names in `redact` add to the defaults, for each client. Headers are masked before the adapter's call returns, and their values are also removed from that call's error message.
- **Built against Ktor 3.3.3**, the lowest version that works. Tests also run on the newest.

## Consequences

- **Starting twice is fine.** Each client calls `inspect()`, in any order and from any thread.
- **Where Inspectra can't run,** such as in a unit test or an Android app's second process, `inspect()` does nothing.
- **The button can start late.** An app may create its client after its first screen, so the button also goes into the screen that is already open.
- **The no-op can stay in an app that isn't minified.** `store-check.py` accepts it, and still fails on everything that records, mocks or shows something.
- **The real library and the no-op can drift apart.** CI compiles the same code, `.github/consumer`, against both.
- `NetworkTool(showOtherText = true)` and `Redaction.showing` are gone: nothing could use them any more.

## Evidence

- `InspectTest` passes on Ktor 3.3.3 and 3.6.2, attached to a finished client.
- `InspectInAppTest` calls `inspect()` in an Android app that gives it nothing else. The same test for iOS waits for the next iOS run.
- What was tried on a real project, and its limits: [section 5 of the design](../design/integration.md#5-checked-on-kmp-mobile-template).
