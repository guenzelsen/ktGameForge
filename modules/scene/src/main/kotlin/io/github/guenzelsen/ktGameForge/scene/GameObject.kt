package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Bounds
import io.github.guenzelsen.ktGameForge.math.Transform
import org.joml.Vector3f
import kotlin.uuid.Uuid

/** A scene node with mesh, components, and children. */
class GameObject(
    var mesh: MeshResource?,
    var texture: TextureResource? = null,
    var name: String = "GameObject",
    val id: Uuid = Uuid.random(),
) {
    var geometryRef: GeometryFile? = null
    var textureRef: String? = null

    /** Tangent-space normal map resolved from the mesh renderer's `normalTexture`. */
    var normalTexture: TextureResource? = null
    var prefabSourceId: String? = null
    var prefabLink: PrefabLink? = null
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

    /** Returns this object’s collider bounds in world space. */
    fun colliderBounds(): AABB? {
        val collider = component<Collider>() ?: return null
        val half = collider.config.halfExtents
        val center = collider.config.center
        val localBounds =
            AABB(
                Vector3f(-half[0], -half[1], -half[2]).add(center[0], center[1], center[2]),
                Vector3f(half[0], half[1], half[2]).add(center[0], center[1], center[2]),
            )
        return Bounds.transform(localBounds, transform.getWorldMatrix())
    }

    /** Returns only this object’s mesh bounds in world space. */
    fun ownBounds(): AABB? = mesh?.let { Bounds.transform(AABB(it.min, it.max), transform.getWorldMatrix()) }

    var isGrounded = false

    /** True while a resting dynamic body is excluded from simulation. Runtime state; never serialized. */
    var sleeping = false
        private set

    /** Seconds this body has stayed grounded and nearly motionless. */
    var restSeconds = 0f

    /** World position recorded when the body fell asleep; a different position wakes it. */
    val restPosition = Vector3f()

    /** World position seen by the previous kinematic pass; null until a mover has been observed once. Runtime state. */
    var lastWorldPosition: Vector3f? = null

    /** Puts a resting body to sleep at its current world [position]. */
    fun sleep(position: Vector3f) {
        sleeping = true
        restPosition.set(position)
        velocity.set(0f, 0f, 0f)
    }

    /** Returns the body to active simulation. */
    fun wake() {
        sleeping = false
        restSeconds = 0f
    }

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

    private fun mergeAABB(
        destMin: Vector3f,
        destMax: Vector3f,
        srcMin: Vector3f,
        srcMax: Vector3f,
    ) {
        destMin.x = destMin.x.coerceAtMost(srcMin.x)
        destMin.y = destMin.y.coerceAtMost(srcMin.y)
        destMin.z = destMin.z.coerceAtMost(srcMin.z)

        destMax.x = destMax.x.coerceAtLeast(srcMax.x)
        destMax.y = destMax.y.coerceAtLeast(srcMax.y)
        destMax.z = destMax.z.coerceAtLeast(srcMax.z)
    }
}
