package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.gameplay.GameplayModule
import io.github.guenzelsen.ktGameForge.gameplay.PuzzleSystem
import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.physics.PhysicsWorld
import io.github.guenzelsen.ktGameForge.scene.AnimationSystem
import io.github.guenzelsen.ktGameForge.scene.ComponentLifecycleSystem
import io.github.guenzelsen.ktGameForge.scene.Scene

/**
 * Composes the simulation systems of one [Scene] and advances them in scheduler order. This is the only place that
 * knows which systems exist; they find each other through the scene's services and events.
 */
class Simulation(
    val scene: Scene,
) {
    private companion object {
        const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
    }

    private val scheduler = SystemScheduler()
    val lifecycle = ComponentLifecycleSystem(scene)
    val animation = AnimationSystem(scene)
    val physics = PhysicsWorld(scene)
    val puzzle = PuzzleSystem(scene)

    init {
        GameplayModule.register()
        // Registration order matters inside a phase: component updates resolve before the puzzle rules read them.
        listOf(lifecycle, animation, physics, puzzle).forEach(scheduler::install)
    }

    /** Adds a system that depends on the frontend or input, such as player controls. Phases keep the step order. */
    fun install(system: EngineSystem) = scheduler.install(system)

    /** Advances every system by one fixed step of [dt] seconds and records its duration in [Scene.stats]. */
    fun step(dt: Float) {
        val start = System.nanoTime()
        scheduler.step(dt)
        scene.stats.stepMilliseconds = (System.nanoTime() - start) / NANOSECONDS_PER_MILLISECOND
    }
}
