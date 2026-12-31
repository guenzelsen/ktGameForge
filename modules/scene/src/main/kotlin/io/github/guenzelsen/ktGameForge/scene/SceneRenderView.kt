package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.graphics.port.LightSource
import io.github.guenzelsen.ktGameForge.graphics.port.RenderMaterial
import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import io.github.guenzelsen.ktGameForge.graphics.port.RenderSettings
import io.github.guenzelsen.ktGameForge.graphics.port.Renderable
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import org.joml.Vector3f

/** Adapts a [Scene] to the [RenderScene] port. The snapshot is taken on creation, so create one per frame. */
class SceneRenderView private constructor(
    scene: Scene,
    skyboxes: (List<String>) -> SkyboxResource?,
) : RenderScene {
    override val renderables: List<Renderable> = scene.objects().mapNotNull { renderable(it, requireMaterial = true) }
    override val lights: List<LightSource> =
        scene.objects().mapNotNull { obj ->
            val config = obj.component<Light>()?.config ?: return@mapNotNull null
            LightSource(
                directional = config.lightKind == LightKinds.DIRECTIONAL,
                world = obj.transform.getWorldMatrix(),
                color = Vector3f(config.color[0], config.color[1], config.color[2]),
                intensity = config.intensity,
                range = config.range,
            )
        }
    override val skybox: SkyboxResource? = scene.skyboxRefs?.let(skyboxes)
    override val settings =
        RenderSettings(
            scene.settings.shadows,
            scene.settings.shadowResolution,
            scene.settings.shadowBias,
            scene.settings.shadowExtent,
            scene.settings.spawn,
            scene.settings.fogEnabled,
            scene.settings.fogColor,
            scene.settings.fogStart,
            scene.settings.fogEnd,
        )

    companion object {
        /**
         * Takes a snapshot of [scene] for rendering. [skyboxes] turns the scene's skybox face paths into a resource;
         * the default draws no skybox.
         */
        fun of(
            scene: Scene,
            skyboxes: (List<String>) -> SkyboxResource? = { null },
        ): RenderScene = SceneRenderView(scene, skyboxes)

        /** Returns [root] and its descendants as draws, whether or not they have a mesh renderer, for selection outlines. */
        fun subtree(root: GameObject): List<Renderable> =
            buildList {
                fun visit(obj: GameObject) {
                    renderable(obj, requireMaterial = false)?.let(::add)
                    obj.children.forEach(::visit)
                }
                visit(root)
            }

        private fun renderable(
            obj: GameObject,
            requireMaterial: Boolean,
        ): Renderable? {
            val config = obj.component<MeshRenderer>()?.config
            if (config == null && requireMaterial) return null
            val mesh = obj.mesh ?: return null
            val material =
                config?.let {
                    RenderMaterial(
                        it.color.let { c -> Vector3f(c[0], c[1], c[2]) },
                        it.specular,
                        it.shininess,
                        MaterialAlpha(it.alphaMode, it.alphaCutoff, it.opacity),
                    )
                }
            return Renderable(mesh, obj.texture, obj.transform.getWorldMatrix(), obj.ownBounds()!!, material, obj.normalTexture)
        }
    }
}
