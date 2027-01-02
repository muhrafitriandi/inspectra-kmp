package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi

/** What all inspected clients of an app share: one list of calls, and one of mocks. */
@InternalInspectraApi
public object NetworkTools {
    private val mocking = MockingTool()
    public val network: NetworkTool = NetworkTool(mocking)
    public val all: List<InspectraTool> = listOf(network, mocking)
}
