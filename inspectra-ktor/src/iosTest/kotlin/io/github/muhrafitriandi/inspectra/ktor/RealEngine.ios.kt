package io.github.muhrafitriandi.inspectra.network.ktor

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin

actual val realEngine: HttpClientEngineFactory<*> = Darwin
