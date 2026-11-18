package com.kotlin.game.engine.testing

import com.kotlin.game.engine.core.Simulation
import com.kotlin.game.engine.gameplay.PuzzleSystem
import com.kotlin.game.engine.physics.api.PlayerBody
import com.kotlin.game.engine.scene.Scene
import java.util.WeakHashMap

private val simulations = WeakHashMap<Scene, Simulation>()

/** The [Simulation] that drives this scene in a test; created on first use so the systems are installed once. */
val Scene.simulation: Simulation get() = simulations.getOrPut(this) { Simulation(this) }

/** Advances the scene's systems by one fixed step of [dt] seconds. */
fun Scene.update(dt: Float) = simulation.step(dt)

/** The simulated player of this scene. */
val Scene.player: PlayerBody get() = simulation.physics.character

/** The puzzle rules of this scene. */
val Scene.puzzle: PuzzleSystem get() = simulation.puzzle
