package io.github.guenzelsen.ktGameForge.scene

/**
 * Adds an [io.github.guenzelsen.ktGameForge.kernel.EngineSystem] to the simulation. Its constructor takes the [Scene] or
 * nothing. Inside a phase, systems run by ascending [order], after the built-in ones; each needs a different order.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class GameSystem(
    val order: Int,
)
