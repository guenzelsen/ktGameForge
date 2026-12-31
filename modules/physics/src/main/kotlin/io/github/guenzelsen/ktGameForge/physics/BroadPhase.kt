package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.scene.GameObject

/** Sweep-and-prune over cached world bounds. Never excludes touching/overlapping bounds. */
class BroadPhase(
    objects: List<GameObject>,
) {
    data class Entry(
        val obj: GameObject,
        val bounds: AABB,
    )

    val entries = objects.mapNotNull { obj -> obj.colliderBounds()?.let { Entry(obj, it) } }.sortedBy { it.bounds.min.x }
    var pairChecks = 0
        private set

    /** Finds candidate object pairs whose bounds overlap. */
    fun overlaps(): Set<Pair<GameObject, GameObject>> {
        pairChecks = 0
        val result = mutableSetOf<Pair<GameObject, GameObject>>()
        for (i in entries.indices) {
            val a = entries[i]
            for (j in i + 1 until entries.size) {
                val b = entries[j]
                if (b.bounds.min.x > a.bounds.max.x) break
                pairChecks++
                if (PhysicsSolver.layersMatch(a.obj, b.obj) && a.bounds.intersects(b.bounds)) {
                    // Stable ordering prevents false exits/enters when objects exchange X order.
                    result.add(if (a.obj.id < b.obj.id) a.obj to b.obj else b.obj to a.obj)
                }
            }
        }
        return result
    }
}
