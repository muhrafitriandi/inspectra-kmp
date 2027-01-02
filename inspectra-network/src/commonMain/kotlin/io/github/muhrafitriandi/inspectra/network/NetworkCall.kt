package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import kotlin.time.Duration
import kotlin.time.Instant

/** One attempt to reach a server, with its secrets masked. A retry or a redirect is a call of its own. */
@InternalInspectraApi
public data class NetworkCall(
    val id: Long,
    val method: String,
    val url: String,
    val startedAt: Instant,
    val requestHeaders: List<Pair<String, String>>,
    val requestBody: NetworkBody,
    val status: Int? = null,
    val responseHeaders: List<Pair<String, String>> = emptyList(),
    val responseBody: NetworkBody? = null,
    val outcome: Outcome = Outcome.InProgress,
    /** From the start to the end of the response. */
    val duration: Duration? = null,
    /** A mock answered, not the server. */
    val isMocked: Boolean = false,
    /** The collection that the mocked answer comes from. Null for a single mock. */
    val playedFrom: String? = null,
)

@InternalInspectraApi
public sealed interface Outcome {
    public data object InProgress : Outcome

    public data object Done : Outcome

    /** The app cancelled the call, or didn't read the response to its end. */
    public data object Stopped : Outcome

    public data class Failed(val reason: String) : Outcome
}

/**
 * @property text what can be shown; null when there is nothing to show, or [note] says why it can't be.
 * @property size in bytes, when known.
 */
@InternalInspectraApi
public data class NetworkBody(
    val text: String?,
    val size: Long?,
    val note: String?,
)
