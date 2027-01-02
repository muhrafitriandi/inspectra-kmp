package io.github.muhrafitriandi.inspectra.network

import kotlin.time.Instant

internal fun call(
    method: String = "GET",
    url: String = "https://a.b/users?page=1",
    headers: List<Pair<String, String>> = emptyList(),
    body: NetworkBody = NetworkBody(null, 0, null),
    status: Int? = 200,
    responseHeaders: List<Pair<String, String>> = emptyList(),
    responseBody: NetworkBody? = null,
    outcome: Outcome = Outcome.Done,
    id: Long = 1,
) = NetworkCall(id, method, url, Instant.fromEpochSeconds(0), headers, body, status, responseHeaders, responseBody, outcome)

internal fun bodyOf(text: String) = NetworkBody(text, text.encodeToByteArray().size.toLong(), null)
