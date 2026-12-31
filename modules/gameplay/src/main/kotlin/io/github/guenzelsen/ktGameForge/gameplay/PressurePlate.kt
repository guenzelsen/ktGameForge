package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.kernel.Phase
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Tracks dynamic bodies overlapping a plate. */
class PressurePlate(
    config: ComponentFile,
) : Behavior(config) {
    override val updatePhase = Phase.GAMEPLAY
    private val occupants = mutableSetOf<GameObject>()
    var active = false
        private set

    override fun onEnter(
        owner: GameObject,
        other: GameObject,
        scene: Scene,
    ) {
        if (other.component<RigidBody>()?.config?.body == BodyTypes.DYNAMIC) occupants.add(other)
    }

    override fun onExit(
        owner: GameObject,
        other: GameObject,
        scene: Scene,
    ) {
        occupants.remove(other)
    }

    override fun onUpdate(
        owner: GameObject,
        scene: Scene,
        dt: Float,
    ) {
        active = occupants.any { !it.held }
    }

    override fun onDestroy(
        owner: GameObject,
        scene: Scene,
    ) {
        occupants.clear()
        active = false
    }
}
