package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.gameplay.api.GameplayStatus
import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.Phase
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.physics.api.PlayerBody
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import org.joml.Vector3f

/** Coordinates the built-in plate, door, checkpoint, and exit sample behaviors. */
class PuzzleSystem(
    private val scene: Scene,
) : EngineSystem,
    GameplayStatus {
    override var plateActive = false
        private set
    override var completed = false
        private set
    override var checkpointSpawn: List<Float>? = null
        private set
    override var checkpointId: String? = null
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
        objects
            .filter {
                it.component<Checkpoint>() != null && it.colliderBounds()?.intersects(playerBounds) == true
            }.forEach { checkpoint ->
                checkpointSpawn = spawnAt(checkpoint)
                checkpointId = checkpoint.id.toString()
                solve(checkpoint)
            }
    }

    private fun spawnAt(checkpoint: GameObject): List<Float> {
        val position = checkpoint.transform.getWorldMatrix().getTranslation(Vector3f())
        return listOf(position.x, scene.settings.spawn[1], position.z)
    }

    override fun resumeAt(checkpointId: String): List<Float>? {
        val checkpoint = scene.find(checkpointId)?.takeIf { it.component<Checkpoint>() != null } ?: return null
        return spawnAt(checkpoint).also { restoreCheckpoint(it, checkpointId) }
    }

    /** Marks the objective tied to [checkpoint]; a checkpoint no objective names solves the first one. */
    private fun solve(checkpoint: GameObject) {
        val index = scene.settings.objectives.indexOfFirst { it.checkpointId == checkpoint.id.toString() }
        solvedThrough = maxOf(solvedThrough, if (index >= 0) index else 0)
    }

    override fun objective(): String {
        if (completed) return scene.settings.completionText
        if (scene.settings.objectives.isEmpty()) return if (plateActive) scene.settings.exitText else "Place the crate on the green pressure plate."
        return scene.settings.objectives
            .withIndex()
            .firstOrNull { !solved(it.index) }
            ?.value
            ?.text ?: scene.settings.exitText
    }

    /** An objective is solved by an open door, or because a checkpoint at or after it was reached. */
    private fun solved(index: Int): Boolean {
        if (index <= solvedThrough) return true
        return scene.settings.objectives[index]
            .doorId
            ?.let { scene.find(it)?.component<Door>()?.open == true } ?: false
    }

    /**
     * Whether the puzzles are solved, so the exit may complete the level. The last objective's door must be open. A
     * last objective without a door means the exit is its goal, so every earlier objective must be solved; a lone
     * doorless objective needs a pressed plate. Without objectives a pressed plate counts.
     */
    fun canComplete(): Boolean {
        val objectives = scene.settings.objectives
        val last = objectives.lastOrNull() ?: return plateActive
        last.doorId?.let { return scene.find(it)?.component<Door>()?.open == true }
        if (objectives.size == 1) return plateActive
        return (0 until objectives.lastIndex).all(::solved)
    }

    /** Marks the level as completed. */
    fun complete() {
        completed = true
    }

    override fun restoreCheckpoint(
        spawn: List<Float>,
        checkpointId: String?,
    ) {
        checkpointSpawn = spawn
        this.checkpointId = checkpointId
        checkpointId?.let(scene::find)?.takeIf { it.component<Checkpoint>() != null }?.let(::solve)
    }

    private fun reset() {
        plateActive = false
        completed = false
        checkpointSpawn = null
        checkpointId = null
        solvedThrough = NONE_SOLVED
    }

    private companion object {
        const val NONE_SOLVED = -1
    }
}
