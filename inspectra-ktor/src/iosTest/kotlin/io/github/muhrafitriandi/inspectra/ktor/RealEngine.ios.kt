package io.github.muhrafitriandi.inspectra.ktor

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin

actual val realEngine: HttpClientEngineFactory<*> = Darwin
