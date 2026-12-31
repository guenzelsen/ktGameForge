package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.scene.GameObject
import kotlin.math.floor

/**
 * A uniform grid over the x/z plane for objects that do not move while it is in use.
 * Build it per simulation step; it stores objects, not bounds, so callers re-read current bounds.
 */
class SpatialIndex(
    objects: List<GameObject>,
) {
    private companion object {
        const val CELL_SIZE = 4f
        const val MAX_CELLS_PER_OBJECT = 4096
        const val CELL_KEY_BITS = 32
        const val CELL_KEY_MASK = 0xFFFFFFFFL
    }

    private val cells = HashMap<Long, MutableList<GameObject>>()
    private val oversized = mutableListOf<GameObject>()

    init {
        for (obj in objects) {
            val bounds = obj.colliderBounds() ?: continue
            val minX = cell(bounds.min.x)
            val maxX = cell(bounds.max.x)
            val minZ = cell(bounds.min.z)
            val maxZ = cell(bounds.max.z)
            if ((maxX - minX + 1L) * (maxZ - minZ + 1L) > MAX_CELLS_PER_OBJECT) {
                oversized.add(obj)
                continue
            }
            for (x in minX..maxX) for (z in minZ..maxZ) cells.getOrPut(key(x, z)) { mutableListOf() }.add(obj)
        }
    }

    /** Returns every indexed object whose cells overlap [region]; callers must still test exact bounds. */
    fun query(region: AABB): Set<GameObject> {
        val found = LinkedHashSet<GameObject>(oversized)
        for (x in cell(region.min.x)..cell(region.max.x)) {
            for (z in cell(region.min.z)..cell(region.max.z)) {
                cells[key(x, z)]?.let(found::addAll)
            }
        }
        return found
    }

    private fun cell(value: Float) = floor(value / CELL_SIZE).toInt()

    private fun key(
        x: Int,
        z: Int,
    ) = ((x.toLong() and CELL_KEY_MASK) shl CELL_KEY_BITS) or (z.toLong() and CELL_KEY_MASK)
}
