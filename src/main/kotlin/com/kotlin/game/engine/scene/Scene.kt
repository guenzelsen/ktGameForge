package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Skybox
import com.kotlin.game.engine.physics.PhysicsSystem

class Scene {
    val gameObjects = ArrayList<GameObject>()
    var skybox: Skybox? = null
    var skyboxRefs: List<String>? = null

    fun update(deltaTime: Float) {
        gameObjects.forEach {
            PhysicsSystem.updateGameObject(it, deltaTime, this)
            it.update(deltaTime)
        }
    }

    fun add(gameObject: GameObject) {
        gameObjects.add(gameObject)
    }

    fun cleanup() {
        gameObjects.forEach { it.cleanup() }
    }
}
