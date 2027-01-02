# 0007: Mocks answer in the adapters, and live on the device

Status: accepted. Date: 2 January 2027. [0008](0008-simple-integration.md) changed its API, its module names and its rules for production.

## Decision

- **A tool of its own, `MockingTool`, passed to `NetworkTool(mocking = …)`.** The network tool has the connection to the app's client. Mocking stays off in production, and whenever it isn't in the app's list of tools, because only `Inspectra.start` switches it on.
- **A mock matches** on method, URL and a text in the request's body. In a URL, `*` stands for any text, and a query matters only when the mock names it, in any order.
- **A mock answers** with a response, "no connection" or a timeout, after an optional delay.
- **The newest comes first,** and the first one that is on and fits answers. A mock for `*` that fails, written first, catches every call without a mock.
- **Ktor:** the mock takes the engine's place. Retries, token refresh, timeouts and validation in the app run as for a real answer.
- **OkHttp:** an application interceptor, in `inspectra-network-okhttp`, because only that kind may answer without the network. It sees a call as the app does, so redirects and an `Authenticator`'s second try aren't separate calls, and a mocked 401 doesn't trigger the `Authenticator`.
- **Visible:** the button says `MOCK` while a mock is on, also after a restart, and the list marks mocked calls. Forgotten mocks cause false bug reports.

## Two additions to the tool contract (0005)

- `start(storage)`: called once, unless the environment turns the tool off. It brings a place for one text on the device.
- `buttonNote`: a few letters for the button.

Both have defaults, so other tools need neither.

## Evidence

- `InspectNetworkTest` in both adapters, against real local servers: status, headers, streams, retries, failures, timeouts during a delay and cancelling.
- The matcher agrees with a regular expression on 2,000 random patterns.
- The OkHttp tests pass with 4.12.0. They also passed with 5.5.1, in one run by hand.

## Consequences

- **Mocks are saved on the device** as text, unlike recorded calls. A mock made from a call starts masked, but whatever someone types into it is kept as typed.
- "Clear all" switches mocks off and keeps them.
- Server-sent events (Ktor) and WebSockets are never mocked.
- Headers that describe the original body are left out. A mock made from a call also loses its cache headers, or the app's HTTP cache could go on answering with it.
- A mocked response needs the dispatcher of Ktor's engine: on iOS, and everywhere from Ktor 4, Ktor reads streams there and crashes without one.
- Ktor's `HttpResponseReceived` events aren't raised for a mock.

## Left out on purpose

Priorities, JSON subset matching, series of answers, changing real responses, and importing or exporting mocks. Each needs a real case first.
