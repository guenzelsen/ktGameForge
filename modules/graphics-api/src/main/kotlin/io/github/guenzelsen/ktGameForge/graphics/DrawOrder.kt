package io.github.guenzelsen.ktGameForge.graphics

import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import org.joml.Vector3f

/** The order in which scene meshes are drawn. */
object DrawOrder {
    /** True when [renderable] is mixed with the surfaces behind it. */
    fun isBlended(renderable: Renderable): Boolean = renderable.material?.alpha?.mode == AlphaMode.BLEND

    /**
     * Returns opaque and masked draws in scene order, followed by blended draws from the farthest to the nearest
     * centre of their bounds as seen from [eye]. Intersecting blended meshes cannot be ordered correctly this way.
     */
    fun sort(
        renderables: List<Renderable>,
        eye: Vector3f,
    ): List<Renderable> {
        val (blended, solid) = renderables.partition(::isBlended)
        if (blended.isEmpty()) return solid
        val center = Vector3f()
        return solid +
            blended
                .map { it to eye.distanceSquared(center.set(it.bounds.min).add(it.bounds.max).mul(0.5f)) }
                .sortedByDescending { it.second }
                .map { it.first }
    }
}
