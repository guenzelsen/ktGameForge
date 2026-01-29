package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.ShaderProgram
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.io.ModelLoader
import com.kotlin.game.engine.math.Transform
import com.kotlin.game.engine.physics.AABB
import org.joml.Vector3f
import java.util.UUID

class GameObject(
    val mesh: Mesh?,
    val texture: Texture? = null,
    val name: String = "GameObject",
    val id: UUID = UUID.randomUUID()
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
        return getAABBRecursive(Vector3f(0f, 0f, 0f), Vector3f(1f, 1f, 1f))
    }

    // Private Helper: Keeps track of where we are in the world
    private fun getAABBRecursive(parentPos: Vector3f, parentScale: Vector3f): AABB? {
        // 1. Calculate MY True World Position & Scale
        // Formula: MyWorld = ParentPos + (MyLocal * ParentScale)
        val worldPos = Vector3f(parentPos).add(
            Vector3f(transform.position).mul(parentScale)
        )
        val worldScale = Vector3f(parentScale).mul(transform.scale)

        val combinedMin = Vector3f(Float.POSITIVE_INFINITY)
        val combinedMax = Vector3f(Float.NEGATIVE_INFINITY)
        var foundAny = false

        // 2. Check SELF
        if (mesh != null) {
            val minMesh = Vector3f(mesh.min)
            val maxMesh = Vector3f(mesh.max)

            // Apply calculated World Transforms
            minMesh.mul(worldScale).add(worldPos)
            maxMesh.mul(worldScale).add(worldPos)

            // Fix flipped min/max if scale is negative
            val realMin = Vector3f(
                minMesh.x.coerceAtMost(maxMesh.x),
                minMesh.y.coerceAtMost(maxMesh.y),
                minMesh.z.coerceAtMost(maxMesh.z)
            )
            val realMax = Vector3f(
                minMesh.x.coerceAtLeast(maxMesh.x),
                minMesh.y.coerceAtLeast(maxMesh.y),
                minMesh.z.coerceAtLeast(maxMesh.z)
            )

            mergeAABB(combinedMin, combinedMax, realMin, realMax)
            foundAny = true
        }

        // 3. Check CHILDREN (Pass our new World coordinates down!)
        for (child in children) {
            val childBox = child.getAABBRecursive(worldPos, worldScale)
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

fun createGameObjectFromModel(filePath: String, name: String = "GameObject"): GameObject {
    val meshList = ModelLoader.loadModel(filePath)
    val root = GameObject(null, name = name)
    meshList.forEach { mesh ->
        val part = GameObject(mesh)
        root.addChild(part)
    }
    return root
}