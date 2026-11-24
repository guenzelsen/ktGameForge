package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.kernel.Phase
import com.kotlin.game.engine.scene.BodyTypes
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.KotlinBehavior
import com.kotlin.game.engine.scene.RigidBody
import com.kotlin.game.engine.scene.Scene

/** Tracks dynamic bodies overlapping a plate. */
class PressurePlate(
    config: ComponentFile,
) : KotlinBehavior(config) {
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
