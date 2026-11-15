package com.kotlin.game.engine.graphics.vulkan

import com.kotlin.game.engine.graphics.SceneLighting
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.MeshRenderer
import com.kotlin.game.engine.scene.Scene
import org.joml.FrustumIntersection
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.abs

/** Converts authored scene meshes into Vulkan draw inputs. */
internal object VulkanSceneDraws {
    /** Visible draws, shadow casters, and the number of renderable objects rejected by the view frustum. */
    data class Collection(val draws: List<VulkanMeshDraw>, val shadowDraws: List<VulkanMeshDraw>, val frustumCulled: Int)

    /** Collects renderable meshes; only frustum rejections count as culled, not skipped or degenerate objects. */
    fun collect(scene: Scene, viewProjection: Matrix4f, culling: Boolean = true): Collection {
        val frustum = if (culling) FrustumIntersection(viewProjection) else null
        var frustumCulled = 0
        val shadowDraws = ArrayList<VulkanMeshDraw>()
        val draws = scene.objects().mapNotNull { obj ->
            val draw = draw(obj) ?: return@mapNotNull null
            shadowDraws.add(draw)
            val bounds = if (frustum != null) obj.ownBounds() else null
            if (bounds != null && !frustum!!.testAab(bounds.min, bounds.max)) {
                frustumCulled++
                return@mapNotNull null
            }
            draw
        }
        return Collection(draws, shadowDraws, frustumCulled)
    }

    /** Draws [root] and its descendants regardless of visibility, for the selection outline. */
    fun outline(root: GameObject): List<VulkanMeshDraw> = buildList {
        fun visit(obj: GameObject) {
            draw(obj, requireRenderer = false)?.let(::add)
            obj.children.forEach(::visit)
        }
        visit(root)
    }

    /** Returns null for objects without a mesh (or mesh renderer, if [requireRenderer]) or with a singular transform. */
    private fun draw(obj: GameObject, requireRenderer: Boolean = true): VulkanMeshDraw? {
        val material = obj.component<MeshRenderer>()?.config
        if (material == null && requireRenderer) return null
        val resource = obj.mesh ?: return null
        val mesh = resource as? VulkanPrototypeMesh ?: error("Scene mesh belongs to another graphics backend.")
        val model = obj.transform.getWorldMatrix()
        if (abs(model.determinant()) < SceneLighting.MINIMUM_RENDER_DETERMINANT) return null
        val texture = obj.texture?.let {
            it as? VulkanPrototypeTexture ?: error("Scene texture belongs to another graphics backend.")
        }
        val tint = material?.color?.let { Vector3f(it[0], it[1], it[2]) } ?: Vector3f(mesh.color)
        return VulkanMeshDraw(mesh, model, texture, tint,
            material?.specular ?: VulkanMeshDraw.DEFAULT_SPECULAR, material?.shininess ?: VulkanMeshDraw.DEFAULT_SHININESS)
    }
}
