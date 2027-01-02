import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.start

fun startDevTools() = Inspectra.start(environment, tools = listOf(network, mocking))
