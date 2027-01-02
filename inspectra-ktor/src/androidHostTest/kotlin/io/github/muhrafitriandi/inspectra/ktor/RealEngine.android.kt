package io.github.muhrafitriandi.inspectra.network.ktor

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual val realEngine: HttpClientEngineFactory<*> = OkHttp
