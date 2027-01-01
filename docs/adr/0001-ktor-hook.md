# 0001: Hook into Ktor by wrapping the engine

Status: replaced by [0006](0006-network-inspector.md), which uses option B. Date: 1 January 2027.

## Decision

`network.wrap(engine)` returns a Ktor `HttpClientEngine`. A plugin on `sendPipeline` is the fallback.

## Evidence

`EngineTest` runs the same 8 tests on OkHttp (host JVM) and on Darwin (iOS simulator), against a real local server. Ktor 3.6.2.

| | A. Engine wrapper | B. Plugin before the engine phase |
| --- | --- | --- |
| Mocks retries and token refresh, server gets 0 requests | Yes | Yes, whether installed first or last |
| A delayed mock hits the app's own timeout | Yes | Yes |
| Passes real calls on | Yes, a 500 KB body whole while keeping 1 KB | Yes, body whole |
| **Keeps a copy of a real response** | **Yes** | **Not tried** |
| 10 parallel real calls | Yes | Not tried |
| Uses of Ktor's internal API | 4 | 1 |
| Shared code mentions Inspectra | No, it takes an engine | No, if the app passes the client configuration in |

A plugin on `on(Send)` is ruled out: installed before `HttpRequestRetry`, it saw 1 of 2 attempts.

## Why A

It is the only one proven for inspection as well as mocking. B is attractive (ordinary `install(…)`, less internal API). Try it again at the start of Phase 2: if it can also copy real responses, prefer B.

## Consequences

- Override `install` in the wrapper, or the wrapped engine installs itself and Inspectra sees nothing.
- Build fake responses with `callContext()`. In B, wait inside `withContext(context.executionContext)`, or the app's timeout doesn't cancel a delayed mock.
- Run these tests against every supported Ktor version.
- Not tested: streaming, SSE, WebSockets, uploads, cancellation by the caller.
