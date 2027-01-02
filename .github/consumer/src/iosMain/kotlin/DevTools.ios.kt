import io.github.muhrafitriandi.inspectra.ktor.inspect
import io.ktor.client.HttpClient

fun start(client: HttpClient) {
    client.inspect()
    client.inspect(redact = setOf("X-Client-Id"))
}
