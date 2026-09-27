package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.ShaderProgram
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.math.Transform
import com.kotlin.game.engine.physics.AABB
import com.kotlin.game.engine.physics.Bounds
import org.joml.Vector3f
import java.util.UUID

class GameObject(
    val mesh: Mesh?,
    val texture: Texture? = null,
    var name: String = "GameObject",
    val id: UUID = UUID.randomUUID()
) {
    var geometryRef: GeometryFile? = null
    var textureRef: String? = null
    val transform = Transform()
    val children = ArrayList<GameObject>()

    val velocity = Vector3f(0f, 0f, 0f)
    var useGravity = false
    var isGrounded = false

    fun addChild(child: GameObject) {
        var ancestor: Transform? = transform
        while (ancestor != null) {
            require(ancestor !== child.transform) { "Hierarchy cycle" }
            ancestor = ancestor.parent
        }
        require(child.transform.parent == null && child !in children) { "Child already has a parent" }
        children.add(child)
        child.transform.parent = transform

    }

    fun update(deltaTime: Float) {
        for (child in children) {
            child.update(deltaTime)
        }
    }

    fun getAABB(): AABB? {
        return getAABBRecursive()
    }

    private fun getAABBRecursive(): AABB? {
        val combinedMin = Vector3f(Float.POSITIVE_INFINITY)
        val combinedMax = Vector3f(Float.NEGATIVE_INFINITY)
        var foundAny = false

        mesh?.let {
            val worldBounds = Bounds.transform(AABB(it.min, it.max), transform.getWorldMatrix())
            mergeAABB(combinedMin, combinedMax, worldBounds.min, worldBounds.max)
            foundAny = true
        }

        for (child in children) {
            val childBox = child.getAABBRecursive()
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
        children.forEach { child ->
            child.cleanup()
        }
    }
}
