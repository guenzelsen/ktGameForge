package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.KotlinBehavior
import com.kotlin.game.engine.scene.Scene

/**
 * Slides its owner back and forth along local X between its start and start + [ComponentFile.travel].
 * Pair it with a kinematic rigid body so the physics pass carries and pushes dynamic bodies.
 */
class MovingPlatform(config: ComponentFile) : KotlinBehavior(config) {
    private companion object {
        const val SPEED = 1.5f
    }

    private var startX = 0f
    private var direction = 1f

    override fun onCreate(owner: GameObject, scene: Scene) {
        startX = owner.transform.position.x
    }

    override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
        val end = startX + config.travel
        var x = owner.transform.position.x + direction * SPEED * dt
        if (x >= end) {
            x = end
            direction = -1f
        } else if (x <= startX) {
            x = startX
            direction = 1f
        }
        owner.transform.position.x = x
    }
}
