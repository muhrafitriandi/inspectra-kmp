@file:Suppress("UNUSED_PARAMETER")

package io.github.muhrafitriandi.inspectra.okhttp

import okhttp3.OkHttpClient

/** Does nothing. In a debug build, `inspectra-okhttp` takes the place of this library. */
@JvmOverloads
public fun OkHttpClient.Builder.inspect(redact: Set<String> = emptySet()): OkHttpClient.Builder = this
