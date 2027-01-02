package io.github.muhrafitriandi.inspectra.core

/** One text that a tool keeps on the device. Both functions can touch the disk, so call them away from the main thread. */
@InternalInspectraApi
public interface ToolStorage {
    public fun read(): String?

    public fun write(text: String)
}
