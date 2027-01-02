package io.github.muhrafitriandi.inspectra.ktor

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual val realEngine: HttpClientEngineFactory<*> = OkHttp
