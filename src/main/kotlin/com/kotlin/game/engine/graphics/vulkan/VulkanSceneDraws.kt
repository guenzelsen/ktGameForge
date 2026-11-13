package com.kotlin.game.engine.graphics.vulkan

import com.kotlin.game.engine.scene.MeshRenderer
import com.kotlin.game.engine.scene.Light
import com.kotlin.game.engine.scene.LightKinds
import com.kotlin.game.engine.scene.Scene
import org.joml.FrustumIntersection
import org.joml.Matrix4f
import org.joml.Vector3f

/** Converts visible authored scene meshes into Vulkan draw inputs. */
internal object VulkanSceneDraws {
    /** Ambient factor when the scene has a directional light; the light adds the remaining illumination. */
    private const val LIT_AMBIENT = 0.28f
    /** Ambient factor without a directional light, so unlit scenes show full material colour. */
    private const val UNLIT_AMBIENT = 1f
    private const val MINIMUM_RENDER_DETERMINANT = 1e-8f

    /** Visible draws plus the number of renderable objects rejected by the view frustum. */
    data class Collection(val draws: List<VulkanMeshDraw>, val frustumCulled: Int)

    /** Collects renderable meshes; only frustum rejections count as culled, not skipped or degenerate objects. */
    fun collect(scene: Scene, viewProjection: Matrix4f, culling: Boolean = true): Collection {
        val frustum = if (culling) FrustumIntersection(viewProjection) else null
        val directional = scene.objects().firstOrNull { obj ->
            obj.component<Light>()?.config?.lightKind == LightKinds.DIRECTIONAL
        }
        val light = directional?.component<Light>()?.config
        val worldLightDirection = directional?.transform?.getWorldMatrix()
            ?.transformDirection(Vector3f(0f, 0f, -1f))?.normalize()
        val lightColor = if (light != null) Vector3f(light.color[0], light.color[1], light.color[2])
            .mul(light.intensity) else Vector3f()
        var frustumCulled = 0
        val draws = scene.objects().mapNotNull { obj ->
            val material = obj.component<MeshRenderer>() ?: return@mapNotNull null
            val resource = obj.mesh ?: return@mapNotNull null
            val mesh = resource as? VulkanPrototypeMesh ?: error("Scene mesh belongs to another graphics backend.")
            val model = obj.transform.getWorldMatrix()
            if (kotlin.math.abs(model.determinant()) < MINIMUM_RENDER_DETERMINANT) return@mapNotNull null
            val bounds = if (frustum != null) obj.ownBounds() else null
            if (bounds != null && !frustum!!.testAab(bounds.min, bounds.max)) {
                frustumCulled++
                return@mapNotNull null
            }
            val texture = obj.texture?.let { it as? VulkanPrototypeTexture
                ?: error("Scene texture belongs to another graphics backend.") }
            val tint = material.config.color.let { Vector3f(it[0], it[1], it[2]) }
            val localLightDirection = worldLightDirection?.let {
                Matrix4f(model).invert().transformDirection(Vector3f(it)).normalize()
            } ?: Vector3f(0f, -1f, 0f)
            VulkanMeshDraw(mesh, model, texture, tint, localLightDirection, lightColor,
                if (light == null) UNLIT_AMBIENT else LIT_AMBIENT)
        }
        return Collection(draws, frustumCulled)
    }
}
