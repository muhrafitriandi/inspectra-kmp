import io.github.muhrafitriandi.inspectra.ktor.inspect
import io.github.muhrafitriandi.inspectra.okhttp.inspect
import io.ktor.client.HttpClient
import okhttp3.OkHttpClient

fun start(client: HttpClient) {
    client.inspect()
    client.inspect(redact = setOf("X-Client-Id"))
}

fun okHttpClient(): OkHttpClient = OkHttpClient.Builder().inspect().build()

fun okHttpClient(names: Set<String>): OkHttpClient = OkHttpClient.Builder().inspect(redact = names).build()
