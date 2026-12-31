package io.github.guenzelsen.ktGameForge.scene

/** Timing and counters of the latest simulation step, written by the systems and read by diagnostics and the editor. */
class SimulationStats {
    /** Wall time of the whole latest step in milliseconds. */
    var stepMilliseconds = 0.0

    /** Object pairs examined by the latest broad-phase overlap pass. */
    var collisionPairChecks = 0
}
