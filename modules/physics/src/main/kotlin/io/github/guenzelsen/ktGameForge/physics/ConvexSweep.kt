package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.SweepHit
import io.github.guenzelsen.ktGameForge.scene.Collider
import io.github.guenzelsen.ktGameForge.scene.ColliderShapes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.abs

/** A world-space half-space with a unit [normal]: the solid lies where `normal · p <= distance`. */
class Plane(
    val normal: Vector3f,
    val distance: Float,
)

/**
 * Collision of boxes with ramp colliders. A box of half-extents `h` centred at `c` touches a convex solid exactly when
 * `c` lies inside the solid grown by the box: the solid's planes offset by the box's support, plus the six box axis
 * planes offset by the solid's extent. Sweeps therefore reduce to a point against half-spaces.
 */
object ConvexSweep {
    private const val MINIMUM_APPROACH = 1e-7f

    /** Returns the ramp's world-space planes, or null when [obj] has no ramp collider. */
    fun rampPlanes(obj: GameObject): List<Plane>? {
        val collider = obj.component<Collider>()?.config ?: return null
        if (collider.shape != ColliderShapes.RAMP) return null
        val half = collider.halfExtents
        val center = Vector3f(collider.center[0], collider.center[1], collider.center[2])
        val rise = half[1] / half[0]
        // Collider-frame planes as normal · (p - center) <= distance. The slope passes through the low edge at -x.
        val local =
            listOf(
                Vector3f(1f, 0f, 0f) to half[0],
                Vector3f(-1f, 0f, 0f) to half[0],
                Vector3f(0f, -1f, 0f) to half[1],
                Vector3f(0f, 0f, 1f) to half[2],
                Vector3f(0f, 0f, -1f) to half[2],
                Vector3f(-rise, 1f, 0f) to 0f,
            )
        val matrix = obj.transform.getWorldMatrix()
        val normalMatrix = Matrix4f(matrix).invert().transpose()
        return local.map { (normal, distance) ->
            val length = normal.length()
            val pointOnPlane = Vector3f(normal).mul(distance / (length * length)).add(center)
            val worldPoint = matrix.transformPosition(pointOnPlane, Vector3f())
            val worldNormal = normalMatrix.transformDirection(Vector3f(normal)).normalize()
            Plane(worldNormal, worldNormal.dot(worldPoint))
        }
    }

    /** Ramp planes grown by a box of [half]-extents, plus the box axis planes, so the box centre can be swept as a point. */
    fun expandedPlanes(
        obj: GameObject,
        half: Vector3f,
    ): List<Plane>? {
        val planes = rampPlanes(obj) ?: return null
        val bounds = obj.colliderBounds() ?: return null
        val grown =
            planes.map { plane ->
                val n = plane.normal
                Plane(n, plane.distance + abs(n.x) * half.x + abs(n.y) * half.y + abs(n.z) * half.z)
            }
        val axes =
            listOf(
                Plane(Vector3f(1f, 0f, 0f), bounds.max.x + half.x),
                Plane(Vector3f(-1f, 0f, 0f), -bounds.min.x + half.x),
                Plane(Vector3f(0f, 1f, 0f), bounds.max.y + half.y),
                Plane(Vector3f(0f, -1f, 0f), -bounds.min.y + half.y),
                Plane(Vector3f(0f, 0f, 1f), bounds.max.z + half.z),
                Plane(Vector3f(0f, 0f, -1f), -bounds.min.z + half.z),
            )
        return grown + axes
    }

    /** Sweeps a box against a ramp and returns the first contact, or null. Penetrating starts are ignored. */
    fun sweepBox(
        box: AABB,
        delta: Vector3f,
        obj: GameObject,
    ): SweepHit? {
        val half = Vector3f(box.max).sub(box.min).mul(0.5f)
        val center = Vector3f(box.min).add(box.max).mul(0.5f)
        return sweepPoint(center, delta, expandedPlanes(obj, half) ?: return null)
    }

    /** Whether a box overlaps a ramp; touching counts, as with [AABB.intersects]. */
    fun overlapsBox(
        box: AABB,
        obj: GameObject,
    ): Boolean {
        val half = Vector3f(box.max).sub(box.min).mul(0.5f)
        val center = Vector3f(box.min).add(box.max).mul(0.5f)
        val planes = expandedPlanes(obj, half) ?: return false
        return planes.all { it.normal.dot(center) - it.distance <= AABB.CONTACT_EPSILON }
    }

    /** Cyrus-Beck sweep of [start] along [delta] against the intersection of [planes]. */
    fun sweepPoint(
        start: Vector3f,
        delta: Vector3f,
        planes: List<Plane>,
    ): SweepHit? {
        var enter = Float.NEGATIVE_INFINITY
        var exit = Float.POSITIVE_INFINITY
        var enterNormal: Vector3f? = null
        for (plane in planes) {
            val n = plane.normal
            val inside = n.dot(start) - plane.distance
            val approach = n.dot(delta)
            if (abs(approach) < MINIMUM_APPROACH) {
                // Parallel to this face: a path that stays on or outside the face never enters the solid's interior.
                if (inside > -AABB.CONTACT_EPSILON) return null
                continue
            }
            if (approach < 0f) {
                // Entering this half-space. A start resting within the contact slack counts as touching.
                val t = if (inside > -AABB.CONTACT_EPSILON) maxOf(-inside / approach, 0f) else -inside / approach
                val current = enterNormal
                if (current == null || t > enter + AABB.CONTACT_EPSILON) {
                    enter = t
                    enterNormal = Vector3f(n)
                } else if (t >= enter - AABB.CONTACT_EPSILON && n.y > current.y) {
                    // A ramp's low edge ties its end face and its slope; the walkable normal is the surface being met.
                    enterNormal = Vector3f(n)
                }
            } else {
                exit = minOf(exit, -inside / approach)
            }
        }
        val normal = enterNormal ?: return null
        if (enter < 0f || enter > exit || enter >= 1f) return null
        return SweepHit(enter, normal)
    }
}
