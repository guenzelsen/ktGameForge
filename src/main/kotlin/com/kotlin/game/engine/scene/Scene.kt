package com.kotlin.game.engine.scene

import com.kotlin.game.engine.core.port.SkyboxResource
import com.kotlin.game.engine.physics.PhysicsSystem
import com.kotlin.game.engine.physics.AABB
import com.kotlin.game.engine.physics.BroadPhase
import com.kotlin.game.engine.physics.SpatialIndex
import org.joml.Vector3f

/** Owns scene objects and advances their simulation. */
class Scene {
    val prefabDiagnostics = mutableListOf<String>()

    private companion object {
        const val PLAYER_HALF_WIDTH = 0.25f
        const val PLAYER_FEET_OFFSET = -1.6f
        const val PLAYER_HEAD_OFFSET = 0.2f
        const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
    }
    val gameObjects = ArrayList<GameObject>()
    var skybox: SkyboxResource? = null
    var skyboxRefs: List<String>? = null
    var settings = SceneSettings()
    val playerPosition = Vector3f()
    val gameplay = SampleGameplay()
    val completed get() = gameplay.completed
    val plateActive get() = gameplay.plateActive
    var playSound: (String) -> Unit = {}
    var collisionPairChecks = 0
        private set
    var physicsMilliseconds = 0.0
        private set
    private val started = LinkedHashMap<Component, GameObject>()
    private val contacts = mutableSetOf<Pair<GameObject, GameObject>>()
    private var collectingContacts = false
    /** Records an overlap discovered during physics simulation. */
    fun recordContact(a: GameObject, b: GameObject) {
        if (collectingContacts) contacts.add(if (a.id < b.id) a to b else b to a)
    }
    private var overlaps = setOf<Pair<GameObject, GameObject>>()
    private var solidIndex: SpatialIndex? = null
    private var movingBodies = emptyList<GameObject>()

    /**
     * Returns objects that might block a mover inside [region]. During the dynamic physics pass this uses a
     * grid of non-dynamic colliders plus a live scan of dynamic bodies; otherwise it scans every object.
     * Callers still filter and test exact bounds.
     */
    fun solidCandidates(region: AABB): Collection<GameObject> {
        val index = solidIndex ?: return objects()
        return index.query(region) + movingBodies
    }

    /** Returns all scene objects, including descendants. */
    fun objects(): List<GameObject> = buildList {
        fun visit(obj: GameObject) { add(obj); obj.children.forEach(::visit) }
        gameObjects.forEach(::visit)
    }
    /** Finds an object by its serialized identifier. */
    fun find(id: String?) = objects().firstOrNull { it.id.toString() == id }
    /** Returns the player collision box in world space. */
    fun playerBounds() = AABB(
        Vector3f(playerPosition).add(-PLAYER_HALF_WIDTH, PLAYER_FEET_OFFSET, -PLAYER_HALF_WIDTH),
        Vector3f(playerPosition).add(PLAYER_HALF_WIDTH, PLAYER_HEAD_OFFSET, PLAYER_HALF_WIDTH)
    )

    /** Advances physics, contacts, and component behavior. */
    fun update(deltaTime: Float) {
        val start = System.nanoTime()
        val objects = objects()
        val live = objects.flatMap { obj -> obj.components.map { it to obj } }.toMap()
        started.keys.toList().filter { it !in live }.forEach { it.onDestroy(started.remove(it)!!, this) }
        live.forEach { (component, owner) ->
            if (component !in started) { started[component] = owner; component.onCreate(owner, this) }
        }
        contacts.clear()
        collectingContacts = true
        try {
            objects.forEach { PhysicsSystem.updateKinematic(it, this) }
            val (dynamic, fixed) = objects.partition { it.component<RigidBody>()?.config?.body == BodyTypes.DYNAMIC }
            movingBodies = dynamic
            solidIndex = SpatialIndex(fixed.filter { it.component<Collider>() != null })
            // Lowest bodies first so a stack resolves from the bottom up.
            objects.sortedBy { if (it.component<RigidBody>()?.config?.body == BodyTypes.DYNAMIC) it.colliderBounds()?.min?.y ?: 0f else Float.NEGATIVE_INFINITY }
                .forEach { PhysicsSystem.updateGameObject(it, deltaTime, this) }
        } finally {
            collectingContacts = false
            solidIndex = null
            movingBodies = emptyList()
        }
        val broadPhase = BroadPhase(objects)
        val next = broadPhase.overlaps() + contacts
        collisionPairChecks = broadPhase.pairChecks
        (next - overlaps).forEach { (a, b) ->
            a.components.forEach { it.onEnter(a, b, this) }
            b.components.forEach { it.onEnter(b, a, this) }
        }
        (overlaps - next).forEach { (a, b) ->
            a.components.filter { it in live }.forEach { it.onExit(a, b, this) }
            b.components.filter { it in live }.forEach { it.onExit(b, a, this) }
        }
        overlaps = next
        val plates = live.keys.filterIsInstance<PressurePlate>()
        plates.forEach { it.onUpdate(live.getValue(it), this, deltaTime) }
        gameplay.update(this, objects, live)
        live.filterKeys { it !is PressurePlate }.forEach { (component, owner) -> component.onUpdate(owner, this, deltaTime) }
        physicsMilliseconds = (System.nanoTime() - start) / NANOSECONDS_PER_MILLISECOND
    }

    /** Adds a root object to the scene. */
    fun add(gameObject: GameObject) {
        gameObjects.add(gameObject)
    }
    /** Releases resources owned by this instance. */
    fun cleanup() {
        started.forEach { (component, owner) -> component.onDestroy(owner, this) }
        started.clear()
        contacts.clear()
        overlaps = emptySet()
        gameplay.reset()
    }
}
