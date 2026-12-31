package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.math.SweepHit
import io.github.guenzelsen.ktGameForge.physics.api.CollisionQueries
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.Collider
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import org.joml.Vector3f
import kotlin.math.pow

/** Movement, collision response, and sweep helpers that work against a [CollisionQueries] world. */
object PhysicsSolver {
    var GRAVITY = 18.0f
    const val AIR_DRAG = 0.98f
    const val FRICTION = 0.8f
    private const val REFERENCE_STEP = 1f / 60f
    private const val MINIMUM_PARENT_DETERMINANT = 1e-6f
    private const val PLAYER_LAYER = 1
    private const val PLAYER_FOOT_CLEARANCE = 0.2f
    private const val SLEEP_SPEED = 0.05f
    private const val SLEEP_DELAY_SECONDS = 0.5f
    private const val WAKE_DISTANCE = 0.001f
    private const val SUPPORT_PROBE = 0.01f
    private const val REST_CONTACT_SLACK = 0.02f
    private const val X_AXIS = 0
    private const val Y_AXIS = 1
    private const val Z_AXIS = 2

    /** Applies gravity and collision response to an object. */
    fun updateGameObject(
        obj: GameObject,
        dt: Float,
        world: CollisionQueries,
    ) {
        if (obj.held) return
        val body = obj.component<RigidBody>()?.config
        if (body?.body != BodyTypes.DYNAMIC) return
        // Dynamic bodies operate in world space; convert the final position back to local space.
        val parent = obj.transform.parent?.getWorldMatrix()
        if (parent != null && kotlin.math.abs(parent.determinant()) < MINIMUM_PARENT_DETERMINANT) return
        val position = obj.transform.getWorldMatrix().getTranslation(Vector3f())
        val bounds = obj.colliderBounds() ?: obj.getAABB() ?: return
        val colliderSize = Vector3f(bounds.max).sub(bounds.min)
        val offset = Vector3f(bounds.min).add(bounds.max).mul(0.5f).sub(position)
        if (obj.sleeping) {
            if (stillSupported(obj, position, colliderSize, offset, world, body.gravity)) return
            obj.wake()
        }

        if (body.gravity) obj.velocity.y -= GRAVITY * dt
        val drag = AIR_DRAG.pow(dt / REFERENCE_STEP)
        obj.velocity.x *= drag
        obj.velocity.z *= drag

        val move = Vector3f(obj.velocity).mul(dt)
        // horizontal move: push dynamic bodies that are hit, then stop along the blocked axis
        for (contact in moveWithSlide(position, Vector3f(move.x, 0f, move.z), colliderSize, world, obj, offset)) {
            val axis = if (contact.normal.x != 0f) X_AXIS else Z_AXIS
            pushBody(contact.other, axis, obj.velocity[axis])
            obj.velocity.setComponent(axis, 0f)
        }
        // vertical move
        val hitSomething = moveVertical(position, move.y, colliderSize, world, obj, offset)
        if (hitSomething) {
            if (obj.velocity.y < 0) {
                obj.isGrounded = true
                val friction = FRICTION.pow(dt / REFERENCE_STEP)
                obj.velocity.x *= friction
                obj.velocity.z *= friction
            }
            obj.velocity.y = 0f
        } else {
            obj.isGrounded = false
        }
        trackRest(obj, position, dt)
        obj.transform.position.set(if (parent != null) parent.invert().transformPosition(position) else position)
    }

    /**
     * Applies a kinematic body's movement since the previous step to dynamic bodies: bodies resting on it are
     * carried by the same displacement, and bodies it now overlaps are pushed out along the movement.
     * The mover itself is never displaced. Call before the dynamic pass.
     */
    fun updateKinematic(
        obj: GameObject,
        world: CollisionQueries,
    ) {
        if (obj.component<RigidBody>()?.config?.body != BodyTypes.KINEMATIC) return
        val position = obj.transform.getWorldMatrix().getTranslation(Vector3f())
        val last = obj.lastWorldPosition
        obj.lastWorldPosition = position
        if (last == null) return
        val delta = Vector3f(position).sub(last)
        if (delta.lengthSquared() == 0f) return
        val now = obj.colliderBounds() ?: return
        val before = AABB(Vector3f(now.min).sub(delta), Vector3f(now.max).sub(delta))
        for (other in world.objects()) {
            if (other.held || other.component<RigidBody>()?.config?.body != BodyTypes.DYNAMIC || !layersMatch(obj, other)) continue
            val box = other.colliderBounds() ?: continue
            if (isRestingOn(box, before)) {
                shiftBody(other, delta, world)
            } else if (overlapsDeeply(box, now)) {
                shiftBody(other, pushOut(box, now, delta), world)
            }
        }
    }

    private fun isRestingOn(
        box: AABB,
        support: AABB,
    ): Boolean =
        kotlin.math.abs(box.min.y - support.max.y) <= REST_CONTACT_SLACK &&
            box.min.x < support.max.x - AABB.CONTACT_EPSILON &&
            box.max.x > support.min.x + AABB.CONTACT_EPSILON &&
            box.min.z < support.max.z - AABB.CONTACT_EPSILON &&
            box.max.z > support.min.z + AABB.CONTACT_EPSILON

    fun overlapsDeeply(
        a: AABB,
        b: AABB,
    ): Boolean =
        (0..2).all {
            a.min[it] < b.max[it] - AABB.CONTACT_EPSILON &&
                a.max[it] > b.min[it] + AABB.CONTACT_EPSILON
        }

    /** The shift that moves [box] out of [mover] along each axis the mover travelled on. */
    fun pushOut(
        box: AABB,
        mover: AABB,
        delta: Vector3f,
    ): Vector3f {
        val shift = Vector3f()
        for (axis in 0..2) {
            val d = delta[axis]
            if (d > 0f) {
                shift.setComponent(axis, mover.max[axis] - box.min[axis])
            } else if (d < 0f) {
                shift.setComponent(axis, mover.min[axis] - box.max[axis])
            }
        }
        return shift
    }

    /** Moves a dynamic body by a world displacement, one axis at a time so walls still stop it. */
    private fun shiftBody(
        obj: GameObject,
        shift: Vector3f,
        world: CollisionQueries,
    ) {
        val parent = obj.transform.parent?.getWorldMatrix()
        if (parent != null && kotlin.math.abs(parent.determinant()) < MINIMUM_PARENT_DETERMINANT) return
        val position = obj.transform.getWorldMatrix().getTranslation(Vector3f())
        val bounds = obj.colliderBounds() ?: return
        val size = Vector3f(bounds.max).sub(bounds.min)
        val offset = Vector3f(bounds.min).add(bounds.max).mul(0.5f).sub(position)
        for (axis in 0..2) moveAxis(position, axis, shift[axis], size, world, obj, offset)
        obj.wake()
        obj.transform.position.set(if (parent != null) parent.invert().transformPosition(position) else position)
    }

    /** Hands a dynamic body the pusher's speed along [axis], so crates shove each other. */
    fun pushBody(
        other: GameObject,
        axis: Int,
        speed: Float,
    ) {
        if (other.component<RigidBody>()?.config?.body != BodyTypes.DYNAMIC || speed == 0f) return
        other.wake()
        other.velocity.setComponent(axis, speed)
    }

    /** Puts a grounded, nearly motionless body to sleep after [SLEEP_DELAY_SECONDS]. */
    private fun trackRest(
        obj: GameObject,
        position: Vector3f,
        dt: Float,
    ) {
        val still = obj.isGrounded && obj.velocity.lengthSquared() < SLEEP_SPEED * SLEEP_SPEED
        obj.restSeconds = if (still) obj.restSeconds + dt else 0f
        if (obj.restSeconds >= SLEEP_DELAY_SECONDS) obj.sleep(position)
    }

    /** Whether a sleeping body can stay asleep: not moved, not launched, and still resting on a surface. */
    private fun stillSupported(
        obj: GameObject,
        position: Vector3f,
        size: Vector3f,
        offset: Vector3f,
        world: CollisionQueries,
        gravity: Boolean,
    ): Boolean {
        if (obj.velocity.lengthSquared() > 0f) return false
        if (position.distanceSquared(obj.restPosition) > WAKE_DISTANCE * WAKE_DISTANCE) return false
        if (!gravity) return true
        return moveAxis(Vector3f(position), Y_AXIS, -SUPPORT_PROBE, size, world, obj, offset) != null
    }

    /** Checks whether two collider layer masks allow contact. */
    fun layersMatch(
        a: GameObject,
        b: GameObject,
    ): Boolean {
        val ac = a.component<Collider>()?.config ?: return true
        val bc = b.component<Collider>()?.config ?: return true
        return ac.layer and bc.mask != 0 && bc.layer and ac.mask != 0
    }

    /** Whether [obj] is a solid collider for a mover; a null [mover] is the player. */
    fun blocks(
        obj: GameObject,
        mover: GameObject?,
    ): Boolean {
        val collider = obj.component<Collider>() ?: return false
        if (obj === mover || obj.held) return false
        if (obj.component<RigidBody>()?.config?.body == BodyTypes.TRIGGER) return false
        return if (mover != null) layersMatch(mover, obj) else collider.config.mask and PLAYER_LAYER != 0
    }

    /** Checks whether a box intersects solid colliders. */
    fun isColliding(
        box: AABB,
        world: CollisionQueries,
        ignore: GameObject?,
    ): Boolean {
        for (obj in world.solidCandidates(box)) {
            if (!blocks(obj, ignore)) continue
            if (overlapsObstacle(box, obj)) {
                if (ignore != null) world.recordContact(ignore, obj)
                return true
            }
        }
        return false
    }

    /** Whether [box] overlaps the collider of [obj], using exact ramp geometry for ramps. */
    fun overlapsObstacle(
        box: AABB,
        obj: GameObject,
    ): Boolean {
        if (ConvexSweep.rampPlanes(obj) != null) return ConvexSweep.overlapsBox(box, obj)
        val objBox = obj.colliderBounds() ?: return false
        return box.intersects(objBox)
    }

    /** Sweeps [box] along [delta] against the collider of [obj], using exact ramp geometry for ramps. */
    fun obstacleSweep(
        box: AABB,
        delta: Vector3f,
        obj: GameObject,
    ): SweepHit? {
        if (ConvexSweep.rampPlanes(obj) != null) return ConvexSweep.sweepBox(box, delta, obj)
        return box.sweep(delta, obj.colliderBounds() ?: return null)
    }

    /** A blocking contact found while moving a box: the object hit, the surface normal, and the distance travelled. */
    class Contact(
        val other: GameObject,
        val normal: Vector3f,
        val distance: Float,
    )

    /** Moves a box horizontally, stopping at each obstacle's time of impact and sliding along it. Returns contacts. */
    fun moveWithSlide(
        position: Vector3f,
        velocity: Vector3f,
        colliderSize: Vector3f,
        world: CollisionQueries,
        ignore: GameObject? = null,
        offset: Vector3f = playerColliderOffset(colliderSize),
    ): List<Contact> =
        listOfNotNull(
            moveAxis(position, X_AXIS, velocity.x, colliderSize, world, ignore, offset),
            moveAxis(position, Z_AXIS, velocity.z, colliderSize, world, ignore, offset),
        )

    /** Moves a box vertically to the first blocking surface and reports a blocking contact. */
    fun moveVertical(
        position: Vector3f,
        amount: Float,
        colliderSize: Vector3f,
        world: CollisionQueries,
        ignore: GameObject? = null,
        offset: Vector3f = playerColliderOffset(colliderSize),
    ): Boolean = moveAxis(position, Y_AXIS, amount, colliderSize, world, ignore, offset) != null

    /** Moves along one axis up to the nearest blocking collider. Returns the contact, or null when unobstructed. */
    fun moveAxis(
        position: Vector3f,
        axis: Int,
        amount: Float,
        colliderSize: Vector3f,
        world: CollisionQueries,
        ignore: GameObject?,
        offset: Vector3f,
    ): Contact? {
        if (amount == 0f) return null
        val center = Vector3f(position).add(offset)
        val half = Vector3f(colliderSize).mul(0.5f)
        val box = AABB(Vector3f(center).sub(half), Vector3f(center).add(half))
        val delta = Vector3f().also { it.setComponent(axis, amount) }
        var nearest: Contact? = null
        var nearestTime = 1f
        val region = AABB(Vector3f(box.min).min(Vector3f(box.min).add(delta)), Vector3f(box.max).max(Vector3f(box.max).add(delta)))
        for (obj in world.solidCandidates(region)) {
            if (!blocks(obj, ignore)) continue
            val hit = obstacleSweep(box, delta, obj) ?: continue
            if (hit.time < nearestTime) {
                nearestTime = hit.time
                nearest = Contact(obj, hit.normal, hit.time * kotlin.math.abs(amount))
            }
        }
        val travelled = if (nearest == null) amount else nearestTime * amount
        position.setComponent(axis, position[axis] + travelled)
        if (nearest != null && ignore != null) world.recordContact(ignore, nearest.other)
        return nearest
    }

    /** Returns the nearest scene object hit within the distance limit. */
    fun raycast(
        ray: Ray,
        world: CollisionQueries,
        maxDistance: Float = Float.MAX_VALUE,
    ): GameObject? {
        var closestObject: GameObject? = null
        var minDistance = maxDistance

        world.objects().forEach { obj ->
            if (obj.held || obj.component<RigidBody>()?.config?.body == BodyTypes.TRIGGER) return@forEach
            val box = obj.colliderBounds() ?: obj.ownBounds() ?: return@forEach
            val distance = box.intersectRay(ray) ?: return@forEach
            if (distance < minDistance && distance >= 0) {
                minDistance = distance
                closestObject = obj
            }
        }
        return closestObject
    }

    private fun playerColliderOffset(size: Vector3f) = Vector3f(0f, -size.y / 2f + PLAYER_FOOT_CLEARANCE, 0f)
}
