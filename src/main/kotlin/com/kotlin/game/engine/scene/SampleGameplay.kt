package com.kotlin.game.engine.scene

import org.joml.Vector3f

/** Coordinates the built-in plate, door, checkpoint, and exit sample behaviors. */
class SampleGameplay {
    var plateActive = false
        private set
    var completed = false
        private set
    var checkpointSpawn: List<Float>? = null
        private set

    /** Resolves all plate targets after contact hooks, before door and exit updates. */
    fun update(scene: Scene, objects: List<GameObject>, components: Map<Component, GameObject>) {
        val plates = components.keys.filterIsInstance<PressurePlate>()
        plateActive = plates.any { it.active }
        objects.forEach { obj ->
            obj.component<Door>()?.open = plates.any { it.active && it.config.target == obj.id.toString() }
        }
        objects.filter { it.component<Checkpoint>() != null && it.colliderBounds()?.intersects(scene.playerBounds()) == true
        }.forEach { checkpoint ->
            val position = checkpoint.transform.getWorldMatrix().getTranslation(Vector3f())
            checkpointSpawn = listOf(position.x, scene.settings.spawn[1], position.z)
        }
    }

    /** Returns the current authored instruction, or the legacy demo instruction. */
    fun objective(scene: Scene): String {
        if (completed) return scene.settings.completionText
        if (scene.settings.objectives.isEmpty()) return if (plateActive) scene.settings.exitText else "Place the crate on the green pressure plate."
        val objectives = if (checkpointSpawn != null) scene.settings.objectives.drop(1) else scene.settings.objectives
        return objectives.firstOrNull { objective ->
            objective.doorId?.let { scene.find(it)?.component<Door>()?.open != true } ?: true
        }?.text ?: scene.settings.exitText
    }

    /** Completes a level after its plate puzzles are active. */
    fun canComplete(scene: Scene): Boolean = scene.settings.objectives.lastOrNull()?.doorId
        ?.let { scene.find(it)?.component<Door>()?.open == true } ?: plateActive

    fun complete() { completed = true }

    /** Carries the reached checkpoint through a fresh puzzle snapshot. */
    fun restoreCheckpoint(spawn: List<Float>) { checkpointSpawn = spawn }

    /** Clears runtime state when a scene is replaced. */
    fun reset() { plateActive = false; completed = false; checkpointSpawn = null }

}
