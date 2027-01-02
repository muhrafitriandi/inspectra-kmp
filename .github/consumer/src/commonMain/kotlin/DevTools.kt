import androidx.compose.ui.graphics.Color
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.network.MockingTool
import io.github.muhrafitriandi.inspectra.network.NetworkTool
import io.github.muhrafitriandi.inspectra.network.ktor.inspect
import io.ktor.client.HttpClientConfig

val mocking = MockingTool()
val network = NetworkTool(Redaction.Default.withNames("nationalId"), mocking = mocking)
val environment = InspectraEnvironment(name = "UAT", color = Color(0xFFFF9800), isProduction = false)

fun HttpClientConfig<*>.devTools() = inspect(network)
