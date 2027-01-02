import android.app.Application
import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.network.okhttp.inspect
import io.github.muhrafitriandi.inspectra.start
import okhttp3.OkHttpClient

fun startDevTools(application: Application) = Inspectra.start(application, environment, tools = listOf(network, mocking))

fun OkHttpClient.Builder.devTools() = inspect(network)
