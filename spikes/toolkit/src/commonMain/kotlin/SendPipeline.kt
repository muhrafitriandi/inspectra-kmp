package dev.inspectra.spike

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.HttpClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpSendPipeline
import io.ktor.client.request.setBody
import io.ktor.client.request.takeFrom
import io.ktor.util.AttributeKey
import io.ktor.util.pipeline.PipelinePhase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Candidate B: a client plugin on the send pipeline, just before the engine. Same `install(…)` as any other plugin. */
class InspectingPlugin(val mock: (Int) -> Mock?) {
    val attempts = mutableListOf<Boolean>()

    class Config { var mock: (Int) -> Mock? = { null } }

    companion object Plugin : HttpClientPlugin<Config, InspectingPlugin> {
        override val key = AttributeKey<InspectingPlugin>("InspectraSpike")
        override fun prepare(block: Config.() -> Unit) = InspectingPlugin(Config().apply(block).mock)
        override fun install(plugin: InspectingPlugin, scope: HttpClient) {
            val phase = PipelinePhase("InspectraSpike")
            scope.sendPipeline.insertPhaseBefore(HttpSendPipeline.Engine, phase)
            scope.sendPipeline.intercept(phase) { content ->
                val answer = plugin.mock(plugin.attempts.size + 1)
                plugin.attempts += (answer != null)
                if (answer == null) return@intercept
                val job = Job(context.executionContext)
                // In the request's own job: HttpTimeout cancels that one, not the coroutine this runs in.
                withContext(context.executionContext) { delay(answer.delayMillis) }
                val request = HttpRequestBuilder().takeFrom(context).apply { setBody(content) }.build()
                finish()
                proceedWith(HttpClientCall(scope, request, answer.toResponse(scope.coroutineContext + job)))
            }
        }
    }
}

fun HttpClientConfig<*>.inspect(mock: (Int) -> Mock?) = install(InspectingPlugin) { this.mock = mock }
