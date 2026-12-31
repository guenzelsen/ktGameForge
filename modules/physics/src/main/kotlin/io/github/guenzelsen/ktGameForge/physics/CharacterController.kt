package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.physics.api.CollisionQueries
import io.github.guenzelsen.ktGameForge.physics.api.MoveIntent
import io.github.guenzelsen.ktGameForge.physics.api.PlayerBody
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.PlayerSettings
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import org.joml.Vector3f
import kotlin.math.cos

/**
 * The player's body. [position] is the eye point; the camera follows it. The body is a box that walks up walkable
 * surfaces, steps onto ledges up to [PlayerSettings.stepHeight], snaps down small drops, rides kinematic movers,
 * is pushed by them, and pushes dynamic bodies. [PhysicsWorld] runs it between the kinematic and dynamic passes.
 * [settings] supplies the current body and movement values, which the editor may change at any time.
 */
class CharacterController(
    private val settings: () -> PlayerSettings,
) : PlayerBody {
    private companion object {
        const val MAX_SLIDES = 4
        const val MINIMUM_MOVE_SQUARED = 1e-12f
        const val MINIMUM_GAIN = 1e-6f
        const val X_AXIS = 0
        const val Z_AXIS = 2
    }

    override val position = Vector3f()
    override val intent = MoveIntent()
    override var grounded = false
        private set
    override val groundNormal = Vector3f(0f, 1f, 0f)

    /** The object the body last stood on, or null while airborne. */
    var support: GameObject? = null
        private set

    private var verticalVelocity = 0f

    /** Seconds since the body was last grounded; infinite until it lands, so a teleported body cannot jump. */
    private var airSeconds = Float.POSITIVE_INFINITY
    private val moverPositions = HashMap<GameObject, Vector3f>()

    /** Places the body at eye [point] and clears motion, contact, and jump state. */
    override fun teleport(point: Vector3f) {
        position.set(point)
        verticalVelocity = 0f
        grounded = false
        groundNormal.set(0f, 1f, 0f)
        support = null
        airSeconds = Float.POSITIVE_INFINITY
        intent.jumpRequested = false
        moverPositions.clear()
    }

    override fun bounds(): AABB = bodyBounds(position, Body(settings()))

    /** Advances the body by [dt] seconds against the solids and movers of [world]. */
    fun step(
        dt: Float,
        world: CollisionQueries,
    ) {
        val settings = settings()
        val body = Body(settings)
        carryAndPushMovers(world, body)

        val wasGrounded = grounded
        val jumped = intent.jumpRequested && airSeconds <= settings.coyoteSeconds
        intent.jumpRequested = false
        if (jumped) {
            verticalVelocity = settings.jumpSpeed
            grounded = false
            support = null
            airSeconds = Float.POSITIVE_INFINITY
        }

        // Walking on a walkable surface follows its plane so the body does not leave the slope.
        val walk = Vector3f(intent.walk).mul(dt)
        if (grounded) walk.y = -(groundNormal.x * walk.x + groundNormal.z * walk.z) / groundNormal.y
        val flat = slide(position, walk, body, world)
        var end = flat.end
        if (flat.contacts.any { it.normal.y < body.walkableCos }) {
            val horizontal = Vector3f(walk.x, 0f, walk.z)
            stepUp(position, horizontal, body, world)?.let {
                if (progressAlong(horizontal, it) > progressAlong(horizontal, end) + MINIMUM_GAIN) end = it
            }
        }
        pushContacts(flat.contacts, settings)

        verticalVelocity -= PhysicsSolver.GRAVITY * dt
        val vertical = slide(end, Vector3f(0f, verticalVelocity * dt, 0f), body, world)
        end = vertical.end
        grounded = false
        support = null
        vertical.contacts.firstOrNull()?.let { hit ->
            if (verticalVelocity <= 0f && hit.normal.y >= body.walkableCos) setGround(hit)
            verticalVelocity = 0f
        }
        if (!grounded && wasGrounded && !jumped) {
            // A small drop keeps the body on the floor below instead of leaving it briefly airborne.
            val probe = slide(end, Vector3f(0f, -settings.snapDistance, 0f), body, world)
            probe.contacts.firstOrNull()?.takeIf { it.normal.y >= body.walkableCos }?.let {
                end = probe.end
                setGround(it)
            }
        }

        airSeconds = if (grounded) 0f else airSeconds + dt
        position.set(end)
    }

    /**
     * Capsule geometry and walking limits derived from the world settings. The capsule is approximated by spheres of
     * [PlayerSettings.radius] spaced at most one radius apart along its axis, which keeps the sides round.
     */
    private class Body(
        val settings: PlayerSettings,
    ) {
        val radius = settings.radius
        val walkableCos = cos(Math.toRadians(settings.slopeLimitDegrees.toDouble())).toFloat()

        /** Sphere centres as heights above the eye, from the bottom sphere to the top sphere. */
        val sphereHeights: List<Float>

        init {
            val bottom = -settings.eyeHeight + radius
            val top = settings.height - settings.eyeHeight - radius
            val gaps = if (top > bottom) kotlin.math.ceil((top - bottom) / radius).toInt() else 0
            sphereHeights = (0..gaps).map { i -> if (gaps == 0) bottom else bottom + (top - bottom) * i / gaps }
        }
    }

    private class Hit(
        val other: GameObject,
        val sweep: SphereSweep.Hit,
    )

    private class Slide(
        val end: Vector3f,
        val contacts: List<PhysicsSolver.Contact>,
    )

    private fun setGround(contact: PhysicsSolver.Contact) {
        grounded = true
        groundNormal.set(contact.normal)
        support = contact.other
    }

    /** Moves the body with the mover it stands on, and pushes it out of any other mover it now overlaps. */
    private fun carryAndPushMovers(
        world: CollisionQueries,
        body: Body,
    ) {
        val seen = HashSet<GameObject>()
        for (obj in world.objects()) {
            if (obj.component<RigidBody>()?.config?.body != BodyTypes.KINEMATIC) continue
            seen.add(obj)
            val now = obj.transform.getWorldMatrix().getTranslation(Vector3f())
            val before = moverPositions.put(obj, now) ?: continue
            val delta = Vector3f(now).sub(before)
            if (delta.lengthSquared() == 0f) continue
            if (obj === support) {
                position.set(slide(position, delta, body, world, ignore = obj).end)
                continue
            }
            val mover = obj.colliderBounds() ?: continue
            val box = bodyBounds(position, body)
            if (!PhysicsSolver.overlapsDeeply(box, mover)) continue
            val shift = PhysicsSolver.pushOut(box, mover, delta)
            position.set(slide(position, shift, body, world, ignore = obj).end)
        }
        moverPositions.keys.retainAll(seen)
    }

    /** Hands each dynamic body the body walked into a speed toward the far side. */
    private fun pushContacts(
        contacts: List<PhysicsSolver.Contact>,
        settings: PlayerSettings,
    ) {
        for (contact in contacts) {
            PhysicsSolver.pushBody(contact.other, X_AXIS, -contact.normal.x * settings.pushSpeed)
            PhysicsSolver.pushBody(contact.other, Z_AXIS, -contact.normal.z * settings.pushSpeed)
        }
    }

    /**
     * Lifts the body by the step height, moves it forward, and drops it back. The forward move reaches at least one
     * radius so the body clears the ledge's front edge before it drops; a shorter move can drop onto the edge itself.
     * The step is accepted only when it lands on a walkable surface, so steep ramps cannot be climbed in steps.
     */
    private fun stepUp(
        start: Vector3f,
        horizontal: Vector3f,
        body: Body,
        world: CollisionQueries,
    ): Vector3f? {
        val stepHeight = body.settings.stepHeight
        val lifted = slide(start, Vector3f(0f, stepHeight, 0f), body, world).end
        val reach = Vector3f(horizontal).also { if (it.lengthSquared() > 0f) it.normalize().mul(maxOf(horizontal.length(), body.radius)) }
        val forward = slide(lifted, reach, body, world).end
        val drop = Vector3f(0f, -(stepHeight + body.settings.snapDistance), 0f)
        val down = slide(forward, drop, body, world)
        val landing = down.contacts.firstOrNull() ?: return null
        return if (landing.normal.y >= body.walkableCos) down.end else null
    }

    /**
     * Moves the body along [delta], stopping at the first blocking collider and sliding along it for the rest of the
     * motion. A surface steeper than the slope limit is treated as a wall for the horizontal part of the motion.
     */
    private fun slide(
        start: Vector3f,
        delta: Vector3f,
        body: Body,
        world: CollisionQueries,
        ignore: GameObject? = null,
    ): Slide {
        val eye = Vector3f(start)
        val remaining = Vector3f(delta)
        val contacts = ArrayList<PhysicsSolver.Contact>()
        repeat(MAX_SLIDES) {
            if (remaining.lengthSquared() <= MINIMUM_MOVE_SQUARED) return Slide(eye, contacts)
            val hit =
                nearestHit(eye, remaining, body, world, ignore) ?: run {
                    eye.add(remaining)
                    return Slide(eye, contacts)
                }
            val time = hit.sweep.time
            eye.add(Vector3f(remaining).mul(time))
            remaining.mul(1f - time)
            val normal = hit.sweep.normal
            contacts.add(PhysicsSolver.Contact(hit.other, Vector3f(normal), time * delta.length()))
            val clip = if (normal.y > 0f && normal.y < body.walkableCos) Vector3f(normal.x, 0f, normal.z).normalize() else Vector3f(normal)
            remaining.sub(Vector3f(clip).mul(remaining.dot(clip)))
        }
        return Slide(eye, contacts)
    }

    /** The nearest solid collider that blocks the body while it moves along [delta]. */
    private fun nearestHit(
        eye: Vector3f,
        delta: Vector3f,
        body: Body,
        world: CollisionQueries,
        ignore: GameObject?,
    ): Hit? {
        val bounds = bodyBounds(eye, body)
        val region =
            AABB(
                Vector3f(bounds.min).min(Vector3f(bounds.min).add(delta)),
                Vector3f(bounds.max).max(Vector3f(bounds.max).add(delta)),
            )
        var nearest: Hit? = null
        for (obj in world.solidCandidates(region)) {
            if (obj === ignore || !PhysicsSolver.blocks(obj, null)) continue
            val planes = ConvexDistance.planesOf(obj) ?: continue
            for (height in body.sphereHeights) {
                val center = Vector3f(eye).add(0f, height, 0f)
                val sweep = SphereSweep.sweep(center, delta, body.radius, planes) ?: continue
                if (nearest == null || sweep.time < nearest.sweep.time) nearest = Hit(obj, sweep)
            }
        }
        return nearest
    }

    /** The axis-aligned box that encloses the capsule, used for region queries and mover overlaps. */
    private fun bodyBounds(
        eye: Vector3f,
        body: Body,
    ): AABB =
        AABB(
            Vector3f(eye).add(-body.radius, -body.settings.eyeHeight, -body.radius),
            Vector3f(eye).add(body.radius, body.settings.height - body.settings.eyeHeight, body.radius),
        )

    /** How far [end] has moved from the start of this step along the horizontal direction [walk]. */
    private fun progressAlong(
        walk: Vector3f,
        end: Vector3f,
    ): Float = (end.x - position.x) * walk.x + (end.z - position.z) * walk.z
}
