package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.ShaderProgram
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.io.ModelLoader
import com.kotlin.game.engine.math.Transform

class GameObject(
    val mesh: Mesh?,
    val texture: Texture? = null
) {

    val transform = Transform()

    private val children = ArrayList<GameObject>()

    fun addChild(child: GameObject) {
        children.add(child)
        child.transform.parent = transform

    }

    fun update(deltaTime: Float) {
        for (child in children) {
            child.update(deltaTime)
        }
    }

    fun render(shader: ShaderProgram) {
        shader.setUniform("uModel", transform.getWorldMatrix())

        if (mesh != null) {
            shader.setUniform("uColor", mesh.color)
            if (texture != null) {
                texture.bind()
            } else {
                Texture.WHITE.bind()
            }
            mesh.render()
        }

        children.forEach { child ->
            child.render(shader)
        }
    }

    fun cleanup() {
        mesh?.cleanup()
        children.forEach { child ->
            child.cleanup()
        }
    }
}

fun createGameObjectFromModel(filePath: String): GameObject {
    val meshList = ModelLoader.loadModel(filePath)
    val root = GameObject(null)
    meshList.forEach { mesh ->
        val part = GameObject(mesh)
        root.addChild(part)
    }
    return root
}