package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.GameModule
import io.github.guenzelsen.ktGameForge.scene.Scene

/** The sample puzzle game: its behaviors and the puzzle rules. */
object GameplayModule : GameModule {
    override val behaviors =
        mapOf(
            BehaviorTypes.PRESSURE_PLATE to ::PressurePlate,
            BehaviorTypes.DOOR to ::Door,
            BehaviorTypes.EXIT to ::Exit,
            BehaviorTypes.CHECKPOINT to ::Checkpoint,
            BehaviorTypes.MOVING_PLATFORM to ::MovingPlatform,
        )

    override fun systems(scene: Scene) = listOf(PuzzleSystem(scene))
}
