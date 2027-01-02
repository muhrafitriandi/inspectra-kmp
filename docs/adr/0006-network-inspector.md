# 0006: The network inspector records through a Ktor plugin

Status: accepted. Replaces [0001](0001-ktor-hook.md). Date: 1 January 2027. [0008](0008-simple-integration.md) changed its API, its module names and its rules for production.

## Decision

- **Hook:** `HttpClientConfig<*>.inspect(network)`, an ordinary Ktor plugin. 0001 preferred it if it could also copy real responses, and it can.
- **Three places in Ktor's pipelines:** just before the engine (every attempt starts there), just after it (status and headers), and at the end of the receive pipeline (the body, already decompressed by Ktor).
- **Two modules:** `inspectra-network` (recorder and screens) doesn't know Ktor; `inspectra-network-ktor` is one small file. OkHttp gets another adapter.
- **The recorder isn't a public API yet.** Adapters use it through the opt-in `InternalInspectraApi`, so mocking can still change it.
- **Masked before it's stored:** URLs, headers, JSON, forms, links inside JSON and text, and links in error messages, which often name the whole URL. Other text has no names to judge by, so only its size is shown unless the app passes `showOtherText = true`.
- **Limits:** 200 calls, 256 KB a body, 10 million characters in total. Memory only.
- **Mocking becomes a tool of its own.** In production the inspector can then run while mocking is off.

## Evidence

`InspectNetworkTest` runs on OkHttp (host) and Darwin (iOS simulator) against a real local server, with Ktor 3.6.2: retries, token refresh, redirects, timeouts, refused and broken connections, uploads, a 3 MB body, parallel calls, streaming, gzip, server-sent events and WebSockets.

## Lessons

- **The end of a body doesn't mean that it is complete.** Ktor's `readAvailable` also returns -1 after a broken connection, and OkHttp's engine ends its stream normally when a call is cancelled. Check `closedCause` and the response's job, or the app gets a cut-off body as if it were whole.
- **A coroutine in a cancelled scope never starts,** so neither does its `finally`. `invokeOnCompletion` always runs.
- **Json's pretty printing changes numbers** (`1.50` becomes `1.5`), so the screen has its own.

## Consequences

- Needs Ktor 3.2 or newer. Only 3.6.2 is tested.
- Shared code never mentions Inspectra, if it takes the client's extra configuration as a parameter ([how](../SETUP.md)).
- A streamed upload shows its size only, and server-sent events and WebSockets show only their start.
- While a response is being streamed, up to 256 KB of it is in memory unmasked. It is masked when the response ends, before anything can show it.
