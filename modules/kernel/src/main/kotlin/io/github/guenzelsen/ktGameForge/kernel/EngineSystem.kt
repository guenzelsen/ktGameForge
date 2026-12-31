package io.github.guenzelsen.ktGameForge.kernel

/** A self-contained part of the engine that takes part in the simulation by attaching steps to a [SystemScheduler]. */
interface EngineSystem {
    /** Registers this system's per-phase work; called once, before the first step. */
    fun install(scheduler: SystemScheduler)
}
