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
    val children = ArrayList<GameObject>()

    val velocity = Vector3f(0f, 0f, 0f)
    var useGravity = false
    var isGrounded = false

    fun addChild(child: GameObject) {
        children.add(child)
        child.transform.parent = transform

    }

    fun update(deltaTime: Float) {
        for (child in children) {
            child.update(deltaTime)
        }
    }

    fun getAABB(): AABB? {
        // 1. Initialize 'min' to Infinity and 'max' to -Infinity
        // This ensures the first valid object we find will set the initial size.
        val combinedMin = Vector3f(Float.POSITIVE_INFINITY)
        val combinedMax = Vector3f(Float.NEGATIVE_INFINITY)
        var foundAny = false

        // 2. Check SELF (if we have a mesh)
        if (mesh != null) {
            val minWorld = Vector3f(mesh.min)
            val maxWorld = Vector3f(mesh.max)

            // Apply Transform (Scale & Position)
            // Note: We multiply scale first, then add position
            minWorld.mul(transform.scale)
            maxWorld.mul(transform.scale)
            minWorld.add(transform.position)
            maxWorld.add(transform.position)

            // Handle negative scale flipping min/max
            val realMin = Vector3f(
                minWorld.x.coerceAtMost(maxWorld.x),
                minWorld.y.coerceAtMost(maxWorld.y),
                minWorld.z.coerceAtMost(maxWorld.z)
            )
            val realMax = Vector3f(
                minWorld.x.coerceAtLeast(maxWorld.x),
                minWorld.y.coerceAtLeast(maxWorld.y),
                minWorld.z.coerceAtLeast(maxWorld.z)
            )

            // Merge into our combined box
            mergeAABB(combinedMin, combinedMax, realMin, realMax)
            foundAny = true
        }

        // 3. Check ALL CHILDREN (Recursive merge)
        for (child in children) {
            val childBox = child.getAABB()
            if (childBox != null) {
                mergeAABB(combinedMin, combinedMax, childBox.min, childBox.max)
                foundAny = true
            }
        }

        return if (foundAny) AABB(combinedMin, combinedMax) else null
    }

    // Helper to keep the main function clean
    private fun mergeAABB(destMin: Vector3f, destMax: Vector3f, srcMin: Vector3f, srcMax: Vector3f) {
        // The "Combined Min" is the smallest value between the two
        destMin.x = destMin.x.coerceAtMost(srcMin.x)
        destMin.y = destMin.y.coerceAtMost(srcMin.y)
        destMin.z = destMin.z.coerceAtMost(srcMin.z)

        // The "Combined Max" is the largest value between the two
        destMax.x = destMax.x.coerceAtLeast(srcMax.x)
        destMax.y = destMax.y.coerceAtLeast(srcMax.y)
        destMax.z = destMax.z.coerceAtLeast(srcMax.z)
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