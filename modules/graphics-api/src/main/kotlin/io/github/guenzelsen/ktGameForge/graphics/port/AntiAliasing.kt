package io.github.guenzelsen.ktGameForge.graphics.port

/** Multisample anti-aliasing of the scene image. */
interface AntiAliasing {
    /** Samples per pixel the device can render the scene with, ascending and starting at 1 (off). */
    val supportedSampleCounts: List<Int>

    /**
     * Samples per pixel of the scene image. A request the device cannot meet becomes the largest supported count
     * below it. Set it only between frames. Throws and keeps the previous count if the device runs out of memory.
     * Rendering lowers the count by itself if the image no longer fits in memory after its size changed.
     */
    var sampleCount: Int
}
