package dev.inspectra.spike

actual fun realEngine(): io.ktor.client.engine.HttpClientEngine = io.ktor.client.engine.okhttp.OkHttp.create()
