package io.github.guenzelsen.ktGameForge.kernel

/** Runs registered system steps in [Phase] order, and in registration order within a phase. */
class SystemScheduler {
    private val steps = Phase.entries.associateWith { mutableListOf<(Float) -> Unit>() }

    /** Registers [step] to run in [phase] with the step length in seconds. */
    fun on(
        phase: Phase,
        step: (Float) -> Unit,
    ) {
        steps.getValue(phase).add(step)
    }

    /** Lets [system] register its steps. */
    fun install(system: EngineSystem) = system.install(this)

    /** Runs every phase once for a step of [dt] seconds. */
    fun step(dt: Float) {
        for (phase in Phase.entries) for (step in steps.getValue(phase)) step(dt)
    }
}
