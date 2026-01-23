package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Skybox

class Scene {
    val gameObjects = ArrayList<GameObject>()
    var skybox: Skybox? = null

    fun add(gameObject: GameObject) {
        gameObjects.add(gameObject)
    }

    fun cleanup() {
        gameObjects.forEach { it.cleanup() }
    }
}