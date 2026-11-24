package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.gameplay.api.GameplayStatus
import com.kotlin.game.engine.kernel.EngineSystem
import com.kotlin.game.engine.kernel.Phase
import com.kotlin.game.engine.kernel.SystemScheduler
import com.kotlin.game.engine.physics.api.PlayerBody
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
import org.joml.Vector3f

/** Coordinates the built-in plate, door, checkpoint, and exit sample behaviors. */
class PuzzleSystem(private val scene: Scene) : EngineSystem, GameplayStatus {
    override var plateActive = false
        private set
    override var completed = false
        private set
    override var checkpointSpawn: List<Float>? = null
        private set

    /** Index of the last objective solved by reaching a checkpoint; earlier objectives are skipped. */
    private var solvedThrough = NONE_SOLVED

    override fun install(scheduler: SystemScheduler) {
        scheduler.on(Phase.GAMEPLAY) { resolve() }
        scene.onCleanup(::reset)
        scene.services.register<GameplayStatus>(this)
        scene.services.register<PuzzleSystem>(this)
    }

    /** Resolves all plate targets after contact hooks, before door and exit updates. */
    private fun resolve() {
        val objects = scene.objects()
        val plates = objects.flatMap { it.components }.filterIsInstance<PressurePlate>()
        plateActive = plates.any { it.active }
        objects.forEach { obj ->
            obj.component<Door>()?.open = plates.any { it.active && it.config.target == obj.id.toString() }
        }
        val playerBounds = scene.services.require<PlayerBody>().bounds()
        objects.filter { it.component<Checkpoint>() != null && it.colliderBounds()?.intersects(playerBounds) == true
        }.forEach { checkpoint ->
            val position = checkpoint.transform.getWorldMatrix().getTranslation(Vector3f())
            checkpointSpawn = listOf(position.x, scene.settings.spawn[1], position.z)
            solve(checkpoint)
        }
    }

    /** Marks the objective tied to [checkpoint]; a checkpoint no objective names solves the first one. */
    private fun solve(checkpoint: GameObject) {
        val index = scene.settings.objectives.indexOfFirst { it.checkpointId == checkpoint.id.toString() }
        solvedThrough = maxOf(solvedThrough, if (index >= 0) index else 0)
    }

    override fun objective(): String {
        if (completed) return scene.settings.completionText
        if (scene.settings.objectives.isEmpty()) return if (plateActive) scene.settings.exitText else "Place the crate on the green pressure plate."
        return scene.settings.objectives.drop(solvedThrough + 1).firstOrNull { objective ->
            objective.doorId?.let { scene.find(it)?.component<Door>()?.open != true } ?: true
        }?.text ?: scene.settings.exitText
    }

    /**
     * Whether the puzzles are solved, so the exit may complete the level: the last objective's door is open, or the
     * last objective has no door because the exit itself is its goal. Without objectives a pressed plate counts.
     */
    fun canComplete(): Boolean {
        val last = scene.settings.objectives.lastOrNull() ?: return plateActive
        return last.doorId?.let { scene.find(it)?.component<Door>()?.open == true } ?: true
    }

    /** Marks the level as completed. */
    fun complete() { completed = true }

    override fun restoreCheckpoint(spawn: List<Float>) {
        checkpointSpawn = spawn
        scene.objects().firstOrNull { checkpoint ->
            checkpoint.component<Checkpoint>() != null && checkpoint.transform.getWorldMatrix().getTranslation(Vector3f()).let {
                it.x == spawn[0] && it.z == spawn[2]
            }
        }?.let(::solve)
    }

    private fun reset() { plateActive = false; completed = false; checkpointSpawn = null; solvedThrough = NONE_SOLVED }

    private companion object {
        const val NONE_SOLVED = -1
    }
}
