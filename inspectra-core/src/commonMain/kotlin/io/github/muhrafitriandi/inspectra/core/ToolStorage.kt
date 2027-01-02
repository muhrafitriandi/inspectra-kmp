package io.github.muhrafitriandi.inspectra.core

/**
 * Texts that a tool keeps on the device, each under a name of letters, digits and dashes. All functions can touch the disk, so call
 * them away from the main thread.
 */
@InternalInspectraApi
public interface ToolStorage {
    public fun names(): List<String>

    public fun read(name: String): String?

    public fun write(name: String, text: String)

    public fun delete(name: String)
}
