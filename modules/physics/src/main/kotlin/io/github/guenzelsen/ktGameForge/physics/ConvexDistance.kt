package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.scene.GameObject
import org.joml.Vector3f
import kotlin.math.sqrt

/**
 * Distance from points to convex solids given as intersections of half-spaces (boxes and ramps). A closest point of a
 * polytope lies on a face, edge, or vertex, and is the projection onto the affine hull of the planes active there.
 * Enumerating every subset of up to three planes therefore gives the exact answer without iteration.
 */
object ConvexDistance {
    private const val FEASIBILITY_TOLERANCE = 1e-5f
    private const val SINGULAR_PIVOT = 1e-9f

    /** Signed distance from a point to a solid (positive outside) and the closest point on the solid. */
    class Closest(
        val distance: Float,
        val point: Vector3f,
    )

    /** The six half-spaces of an axis-aligned box. */
    fun boxPlanes(box: AABB): List<Plane> =
        listOf(
            Plane(Vector3f(1f, 0f, 0f), box.max.x),
            Plane(Vector3f(-1f, 0f, 0f), -box.min.x),
            Plane(Vector3f(0f, 1f, 0f), box.max.y),
            Plane(Vector3f(0f, -1f, 0f), -box.min.y),
            Plane(Vector3f(0f, 0f, 1f), box.max.z),
            Plane(Vector3f(0f, 0f, -1f), -box.min.z),
        )

    /** The solid of a collider: its ramp planes, or its box for a box collider. Null when [obj] has no bounds. */
    fun planesOf(obj: GameObject): List<Plane>? = ConvexSweep.rampPlanes(obj) ?: obj.colliderBounds()?.let(::boxPlanes)

    /** Returns the closest point of the solid to [point]. Points inside the solid get a negative distance. */
    fun closest(
        point: Vector3f,
        planes: List<Plane>,
    ): Closest {
        var minimumSlack = Float.POSITIVE_INFINITY
        var outside = false
        for (plane in planes) {
            val slack = plane.distance - plane.normal.dot(point)
            if (slack < 0f) outside = true
            minimumSlack = minOf(minimumSlack, slack)
        }
        if (!outside) return Closest(-minimumSlack, Vector3f(point))

        var bestSquared = Float.POSITIVE_INFINITY
        var bestPoint: Vector3f? = null

        fun consider(active: IntArray) {
            val projected = project(point, planes, active) ?: return
            if (!feasible(projected, planes)) return
            val squared = Vector3f(projected).sub(point).lengthSquared()
            if (squared < bestSquared) {
                bestSquared = squared
                bestPoint = projected
            }
        }
        val count = planes.size
        for (i in 0 until count) {
            consider(intArrayOf(i))
            for (j in i + 1 until count) {
                consider(intArrayOf(i, j))
                for (k in j + 1 until count) consider(intArrayOf(i, j, k))
            }
        }
        return Closest(sqrt(bestSquared), bestPoint ?: Vector3f(point))
    }

    /** Projects [point] onto the intersection of the planes at [active], or returns null when they are parallel. */
    private fun project(
        point: Vector3f,
        planes: List<Plane>,
        active: IntArray,
    ): Vector3f? {
        val size = active.size
        val gram = Array(size) { row -> FloatArray(size) { column -> planes[active[row]].normal.dot(planes[active[column]].normal) } }
        val residual = FloatArray(size) { row -> planes[active[row]].distance - planes[active[row]].normal.dot(point) }
        val lambda = solve(gram, residual) ?: return null
        val result = Vector3f(point)
        for (row in 0 until size) result.add(Vector3f(planes[active[row]].normal).mul(lambda[row]))
        return result
    }

    private fun feasible(
        point: Vector3f,
        planes: List<Plane>,
    ): Boolean = planes.all { it.normal.dot(point) <= it.distance + FEASIBILITY_TOLERANCE }

    /** Gaussian elimination with partial pivoting for the at most three-by-three Gram systems. */
    private fun solve(
        matrix: Array<FloatArray>,
        rhs: FloatArray,
    ): FloatArray? {
        val size = rhs.size
        val a = Array(size) { row -> matrix[row].copyOf() }
        val b = rhs.copyOf()
        for (column in 0 until size) {
            val pivot = (column until size).maxBy { kotlin.math.abs(a[it][column]) }
            if (kotlin.math.abs(a[pivot][column]) < SINGULAR_PIVOT) return null
            if (pivot != column) {
                a[pivot] = a[column].also { a[column] = a[pivot] }
                b[pivot] = b[column].also { b[column] = b[pivot] }
            }
            for (row in column + 1 until size) {
                val factor = a[row][column] / a[column][column]
                for (k in column until size) a[row][k] -= factor * a[column][k]
                b[row] -= factor * b[column]
            }
        }
        val x = FloatArray(size)
        for (row in size - 1 downTo 0) {
            var sum = b[row]
            for (k in row + 1 until size) sum -= a[row][k] * x[k]
            x[row] = sum / a[row][row]
        }
        return x
    }
}
