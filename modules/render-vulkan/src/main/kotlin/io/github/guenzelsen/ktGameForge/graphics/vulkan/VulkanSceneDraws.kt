package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.DrawOrder
import io.github.guenzelsen.ktGameForge.graphics.SceneLighting
import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import org.joml.FrustumIntersection
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.abs

/** Converts authored scene meshes into Vulkan draw inputs. */
internal object VulkanSceneDraws {
    /** Visible draws, shadow casters, and the number of renderable objects rejected by the view frustum. */
    data class Collection(
        val draws: List<VulkanMeshDraw>,
        val shadowDraws: List<VulkanMeshDraw>,
        val frustumCulled: Int,
    )

    /** Collects renderable meshes; only frustum rejections count as culled, not skipped or degenerate objects. */
    fun collect(
        scene: RenderScene,
        viewProjection: Matrix4f,
        culling: Boolean = true,
        eye: Vector3f = Vector3f(),
    ): Collection {
        val frustum = if (culling) FrustumIntersection(viewProjection) else null
        var frustumCulled = 0
        val shadowDraws = ArrayList<VulkanMeshDraw>()
        val draws =
            DrawOrder.sort(scene.renderables, eye).mapNotNull { renderable ->
                val draw = draw(renderable) ?: return@mapNotNull null
                if (!DrawOrder.isBlended(renderable)) shadowDraws.add(draw)
                val bounds = if (frustum != null) renderable.bounds else null
                if (bounds != null && !frustum!!.testAab(bounds.min, bounds.max)) {
                    frustumCulled++
                    return@mapNotNull null
                }
                draw
            }
        return Collection(draws, shadowDraws, frustumCulled)
    }

    /** Draws [objects] regardless of visibility, for the selection outline. */
    fun outline(objects: List<Renderable>): List<VulkanMeshDraw> = objects.mapNotNull(::draw)

    /** Returns null for meshes with a singular transform. */
    private fun draw(renderable: Renderable): VulkanMeshDraw? {
        val mesh = renderable.mesh as? VulkanPrototypeMesh ?: error("Scene mesh belongs to another graphics backend.")
        val model = renderable.model
        if (abs(model.determinant()) < SceneLighting.MINIMUM_RENDER_DETERMINANT) return null
        val texture =
            renderable.texture?.let {
                it as? VulkanPrototypeTexture ?: error("Scene texture belongs to another graphics backend.")
            }
        val material = renderable.material
        val tint = material?.tint ?: Vector3f(mesh.color)
        val normalTexture =
            renderable.normalTexture?.let {
                it as? VulkanPrototypeTexture ?: error("Scene normal map belongs to another graphics backend.")
            }
        return VulkanMeshDraw(
            mesh,
            model,
            texture,
            normalTexture,
            tint,
            material?.specular ?: VulkanMeshDraw.DEFAULT_SPECULAR,
            material?.shininess ?: VulkanMeshDraw.DEFAULT_SHININESS,
            material?.alpha ?: MaterialAlpha(),
        )
    }
}
