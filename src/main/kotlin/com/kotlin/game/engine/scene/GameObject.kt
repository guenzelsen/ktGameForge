package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.ShaderProgram
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.io.ModelLoader
import com.kotlin.game.engine.math.Transform
import com.kotlin.game.engine.physics.AABB
import org.joml.Vector3f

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

    // Get the AABB in World Space (adjusted for position & scale)
    // Note: This simple version ignores Rotation for physics (common in simple engines)
    fun getAABB(): AABB? {
        if (mesh == null) return null

        val minWorld = Vector3f(mesh.min)
        val maxWorld = Vector3f(mesh.max)

        // 1. Scale
        minWorld.mul(transform.scale)
        maxWorld.mul(transform.scale)

        // 2. Translate
        minWorld.add(transform.position)
        maxWorld.add(transform.position)

        // 3. Fix "Negative Scale" or "Flipped Min/Max" issues
        // If we scale by a negative number, min might become > max.
        // Or if we rotate (not handled here), the bounding box needs to grow.
        // For simple AABB, we just ensure min < max on all axes.
        val realMin = Vector3f()
        val realMax = Vector3f()

        realMin.x = minWorld.x.coerceAtMost(maxWorld.x)
        realMin.y = minWorld.y.coerceAtMost(maxWorld.y)
        realMin.z = minWorld.z.coerceAtMost(maxWorld.z)

        return AABB(realMin, realMax)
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