package com.kotlin.game.engine.scene

import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.ShaderProgram
import com.kotlin.game.engine.graphics.ShaderUniforms
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.math.Transform
import com.kotlin.game.engine.physics.AABB
import com.kotlin.game.engine.physics.Bounds
import org.joml.Vector3f
import java.util.UUID

/** A scene node with mesh, components, and children. */
class GameObject(
    val mesh: Mesh?,
    var texture: Texture? = null,
    var name: String = "GameObject",
    val id: UUID = UUID.randomUUID()
) {
    private companion object {
        const val MINIMUM_RENDER_DETERMINANT = 1e-8f
        const val DEFAULT_SPECULAR = 0.3f
        const val DEFAULT_SHININESS = 32f
    }
    var geometryRef: GeometryFile? = null
    var textureRef: String? = null
    val components = ArrayList<Component>()
    /** Returns the first component of the requested type. */
    inline fun <reified T : Component> component(): T? = components.filterIsInstance<T>().firstOrNull()
    /** Replaces components from serialized settings. */
    fun setComponents(files: List<ComponentFile>) {
        components.clear()
        components.addAll(files.map(Components::create))
    }
    var held = false
    val transform = Transform()
    val children = ArrayList<GameObject>()

    val velocity = Vector3f(0f, 0f, 0f)
    private var legacyGravity = false
    var useGravity: Boolean
        get() = component<RigidBody>()?.config?.let { it.body == BodyTypes.DYNAMIC && it.gravity } ?: legacyGravity
        set(value) {
            legacyGravity = value
            component<RigidBody>()?.let { it.config = it.config.copy(gravity = value) }
        }

    /** Returns this object’s collider bounds in world space. */
    fun colliderBounds(): AABB? {
        val collider = component<Collider>() ?: return null
        val half = collider.config.halfExtents
        val center = collider.config.center
        val localBounds = AABB(
            Vector3f(-half[0], -half[1], -half[2]).add(center[0], center[1], center[2]),
            Vector3f(half[0], half[1], half[2]).add(center[0], center[1], center[2])
        )
        return Bounds.transform(localBounds, transform.getWorldMatrix())
    }

    /** Returns only this object’s mesh bounds in world space. */
    fun ownBounds(): AABB? = mesh?.let { Bounds.transform(AABB(it.min, it.max), transform.getWorldMatrix()) }

    var isGrounded = false

    /** Attaches a child while preventing hierarchy cycles. */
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

    /** Advances child objects recursively. */
    fun update(deltaTime: Float) {
        for (child in children) {
            child.update(deltaTime)
        }
    }

    /** Returns combined mesh bounds for this object and descendants. */
    fun getAABB(): AABB? = getAABBRecursive()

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

    private fun mergeAABB(destMin: Vector3f, destMax: Vector3f, srcMin: Vector3f, srcMax: Vector3f) {
        destMin.x = destMin.x.coerceAtMost(srcMin.x)
        destMin.y = destMin.y.coerceAtMost(srcMin.y)
        destMin.z = destMin.z.coerceAtMost(srcMin.z)

        destMax.x = destMax.x.coerceAtLeast(srcMax.x)
        destMax.y = destMax.y.coerceAtLeast(srcMax.y)
        destMax.z = destMax.z.coerceAtLeast(srcMax.z)
    }

    /** Draws this object’s mesh with its material settings. */
    fun renderMesh(shader: ShaderProgram) {
        val model = transform.getWorldMatrix()
        if (kotlin.math.abs(model.determinant()) < MINIMUM_RENDER_DETERMINANT) return
        shader.setUniform(ShaderUniforms.MODEL, model)

        if (mesh != null) {
            val material = component<MeshRenderer>()?.config
            shader.setUniform(ShaderUniforms.COLOR, material?.color?.let { Vector3f(it[0], it[1], it[2]) } ?: mesh.color)
            shader.setUniform(ShaderUniforms.SPECULAR, material?.specular ?: DEFAULT_SPECULAR)
            shader.setUniform(ShaderUniforms.SHININESS, material?.shininess ?: DEFAULT_SHININESS)
            (texture ?: Texture.WHITE).bind()
            mesh.render()
        }

    }

    /** Draws this object and its descendants. */
    fun render(shader: ShaderProgram) {
        renderMesh(shader)
        children.forEach { it.render(shader) }
    }

    /** Releases resources owned by this instance. */
    fun cleanup() {
        children.forEach { child ->
            child.cleanup()
        }
    }
}
