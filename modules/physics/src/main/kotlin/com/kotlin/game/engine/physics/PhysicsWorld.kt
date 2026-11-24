package com.kotlin.game.engine.physics

import com.kotlin.game.engine.kernel.EngineSystem
import com.kotlin.game.engine.kernel.Phase
import com.kotlin.game.engine.kernel.SystemScheduler
import com.kotlin.game.engine.math.AABB
import com.kotlin.game.engine.math.Ray
import com.kotlin.game.engine.physics.api.CollisionQueries
import com.kotlin.game.engine.physics.api.PlayerBody
import com.kotlin.game.engine.scene.BodyTypes
import com.kotlin.game.engine.scene.Collider
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.OverlapEvent
import com.kotlin.game.engine.scene.RigidBody
import com.kotlin.game.engine.scene.Scene

/**
 * Simulates the bodies of a [Scene]: kinematic carriers, the player's [character], and dynamic bodies, then reports
 * overlap changes as [OverlapEvent]s. Other systems reach it through [CollisionQueries] and [PlayerBody].
 */
class PhysicsWorld(
    private val scene: Scene,
) : EngineSystem,
    CollisionQueries {
    /** The player's body. */
    val character = CharacterController { scene.settings.player }

    private val contacts = mutableSetOf<Pair<GameObject, GameObject>>()
    private var collectingContacts = false
    private var overlaps = setOf<Pair<GameObject, GameObject>>()
    private var solidIndex: SpatialIndex? = null
    private var movingBodies = emptyList<GameObject>()
    private var simulated = emptyList<GameObject>()

    override fun install(scheduler: SystemScheduler) {
        scheduler.on(Phase.PHYSICS, ::simulate)
        scheduler.on(Phase.CONTACTS) { reportOverlaps() }
        scene.onCleanup {
            contacts.clear()
            overlaps = emptySet()
        }
        scene.services.register<CollisionQueries>(this)
        scene.services.register<PlayerBody>(character)
    }

    override fun objects(): List<GameObject> = scene.objects()

    override fun solidCandidates(region: AABB): Collection<GameObject> {
        val index = solidIndex ?: return objects()
        return index.query(region) + movingBodies
    }

    override fun recordContact(
        a: GameObject,
        b: GameObject,
    ) {
        if (collectingContacts) contacts.add(if (a.id < b.id) a to b else b to a)
    }

    override fun raycast(
        ray: Ray,
        maxDistance: Float,
    ): GameObject? = PhysicsSolver.raycast(ray, this, maxDistance)

    override fun isColliding(
        box: AABB,
        ignore: GameObject?,
    ): Boolean = PhysicsSolver.isColliding(box, this, ignore)

    private fun simulate(dt: Float) {
        val objects = objects()
        simulated = objects
        contacts.clear()
        collectingContacts = true
        try {
            objects.forEach { PhysicsSolver.updateKinematic(it, this) }
            character.step(dt, this)
            val (dynamic, fixed) = objects.partition { it.component<RigidBody>()?.config?.body == BodyTypes.DYNAMIC }
            movingBodies = dynamic
            solidIndex = SpatialIndex(fixed.filter { it.component<Collider>() != null })
            // Lowest bodies first so a stack resolves from the bottom up.
            objects
                .sortedBy {
                    if (it.component<RigidBody>()?.config?.body ==
                        BodyTypes.DYNAMIC
                    ) {
                        it.colliderBounds()?.min?.y ?: 0f
                    } else {
                        Float.NEGATIVE_INFINITY
                    }
                }.forEach { PhysicsSolver.updateGameObject(it, dt, this) }
        } finally {
            collectingContacts = false
            solidIndex = null
            movingBodies = emptyList()
        }
    }

    private fun reportOverlaps() {
        val broadPhase = BroadPhase(simulated)
        val next = broadPhase.overlaps() + contacts
        scene.stats.collisionPairChecks = broadPhase.pairChecks
        (next - overlaps).forEach { (a, b) -> scene.events.publish(OverlapEvent.Began(a, b)) }
        (overlaps - next).forEach { (a, b) -> scene.events.publish(OverlapEvent.Ended(a, b)) }
        overlaps = next
    }
}
