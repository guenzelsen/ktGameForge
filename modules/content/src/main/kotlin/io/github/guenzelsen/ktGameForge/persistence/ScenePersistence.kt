package io.github.guenzelsen.ktGameForge.persistence

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.document.ComponentReferences
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.MeshRenderer
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import io.github.guenzelsen.ktGameForge.scene.SceneSettings
import org.joml.Vector3f
import kotlin.uuid.Uuid

/** Converts between runtime scenes and scene documents. */
object ScenePersistence {
    private const val BOUNDS_HALF = 0.5f
    private const val MINIMUM_COLLIDER_EXTENT = 0.01f

    /** Captures the current scene as serializable data. */
    fun capture(scene: Scene): SceneFile =
        SceneFile(
            objects = scene.gameObjects.map(::captureObject),
            skybox = scene.skyboxRefs,
            settings = scene.settings,
        )

    /** Captures an object and its children as serializable data. */
    fun captureObject(obj: GameObject): ObjectFile =
        ObjectFile(
            id = obj.id.toString(),
            name = obj.name,
            position = obj.transform.position.toList(),
            rotation = obj.transform.rotation.toList(),
            scale = obj.transform.scale.toList(),
            geometry = obj.geometryRef,
            texture = obj.textureRef,
            children = obj.children.map(::captureObject),
            components = obj.components.map { it.config },
            prefabSourceId = obj.prefabSourceId,
            prefabLink = obj.prefabLink,
        )

    private fun Vector3f.toList() = listOf(x, y, z)

    /** Build first, then replace the active scene, so a failed load leaves it intact. */
    fun apply(
        scene: Scene,
        file: SceneFile,
        assets: AssetManager,
        refreshPrefabs: Boolean = false,
    ) {
        SceneFiles.validate(file)
        val issues = mutableListOf<String>()
        val loaded = if (refreshPrefabs) Prefabs.refreshAvailable(file, assets.project, issues) else file
        issues += ComponentReferences.missing(loaded)
        val roots = loaded.objects.map { buildObject(it, assets) }.toMutableList()
        file.skybox?.let(assets::skybox) // Fail before the scene is touched if the faces cannot be loaded.
        scene.cleanup()
        scene.gameObjects.clear()
        scene.gameObjects.addAll(roots)
        scene.prefabDiagnostics.clear()
        scene.prefabDiagnostics.addAll(issues)
        scene.skyboxRefs = file.skybox
        scene.settings = file.settings ?: SceneSettings()
        assets.collectUnused(scene)
    }

    /** Creates a new primitive with a mesh renderer, a collider fitted to its mesh, and a static body. */
    fun createPrimitive(
        name: String,
        geometry: GeometryFile,
        assets: AssetManager,
    ): GameObject {
        val obj = buildObject(ObjectFile(id = Uuid.random().toString(), name = name, geometry = geometry), assets)
        val mesh = requireNotNull(obj.mesh) { "Unknown primitive '${geometry.type}'" }
        val half = Vector3f(mesh.max).sub(mesh.min).mul(BOUNDS_HALF)
        val center = Vector3f(mesh.max).add(mesh.min).mul(BOUNDS_HALF)
        obj.setComponents(
            listOf(
                ComponentFile(type = ComponentTypes.MESH_RENDERER, color = mesh.color.toList()),
                ComponentFile(
                    type = ComponentTypes.COLLIDER,
                    center = center.toList(),
                    halfExtents = half.toList().map { it.coerceAtLeast(MINIMUM_COLLIDER_EXTENT) },
                ),
                ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.STATIC, gravity = false),
            ),
        )
        return obj
    }

    /** Builds one runtime object from serialized data. */
    fun buildObject(
        file: ObjectFile,
        assets: AssetManager,
    ): GameObject {
        val geometry = file.geometry
        val mesh =
            when (geometry?.type) {
                GeometryTypes.MODEL -> assets.model(geometry.path!!, geometry.mesh!!, geometry.meshName)
                GeometryTypes.CUBE -> assets.cube()
                GeometryTypes.WEDGE -> assets.wedge()
                GeometryTypes.FLOOR -> assets.floor(geometry.size!!)
                else -> null
            }
        val obj = GameObject(mesh, name = file.name, id = Uuid.parse(file.id))
        obj.geometryRef = geometry
        obj.textureRef = file.texture
        obj.prefabSourceId = file.prefabSourceId
        obj.prefabLink = file.prefabLink
        obj.transform.position.set(file.position[0], file.position[1], file.position[2])
        obj.transform.rotation.set(file.rotation[0], file.rotation[1], file.rotation[2])
        obj.transform.scale.set(file.scale[0], file.scale[1], file.scale[2])
        obj.setComponents(file.components)
        obj.component<MeshRenderer>()?.config?.texture?.let {
            obj.textureRef = it
        }
        assets.refreshTexture(obj)
        obj
            .component<MeshRenderer>()
            ?.config
            ?.normalTexture
            ?.let { obj.normalTexture = assets.normalTexture(it) }
        file.children.forEach { obj.addChild(buildObject(it, assets)) }
        return obj
    }
}
