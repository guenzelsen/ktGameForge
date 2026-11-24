package com.kotlin.game.engine.persistence

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.document.ComponentReferences
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.math.AABB
import com.kotlin.game.engine.math.Bounds
import com.kotlin.game.engine.scene.BodyTypes
import com.kotlin.game.engine.scene.Collider
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.GeometryTypes
import com.kotlin.game.engine.scene.Interactable
import com.kotlin.game.engine.scene.Light
import com.kotlin.game.engine.scene.MeshRenderer
import com.kotlin.game.engine.scene.ObjectFile
import com.kotlin.game.engine.scene.RigidBody
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneFile
import com.kotlin.game.engine.scene.SceneSettings
import org.joml.Vector3f
import java.util.UUID

/** Converts between runtime scenes and scene documents. */
object ScenePersistence {
    private const val LEGACY_VERSION = 1
    private const val LEGACY_LIGHT_NAME = "Legacy light"
    private const val LEGACY_LIGHT_ID = "legacy-scene-light"
    private const val LEGACY_LIGHT_INTENSITY = 2f
    private const val LEGACY_LIGHT_RANGE = 100f
    private val legacyLightPosition = Vector3f(10f, 20f, 2f)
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
            useGravity = obj.component<RigidBody>()?.config?.let { it.body == BodyTypes.DYNAMIC && it.gravity } ?: false,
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
        if (file.version == LEGACY_VERSION) {
            roots.add(
                GameObject(null, name = LEGACY_LIGHT_NAME, id = UUID.nameUUIDFromBytes(LEGACY_LIGHT_ID.toByteArray())).also {
                    it.transform.position.set(legacyLightPosition)
                    it.components.add(
                        Light(ComponentFile(type = ComponentTypes.LIGHT, intensity = LEGACY_LIGHT_INTENSITY, range = LEGACY_LIGHT_RANGE)),
                    )
                },
            )
        }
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
        val obj = GameObject(mesh, file.texture?.let(assets::texture), file.name, UUID.fromString(file.id))
        obj.geometryRef = geometry
        obj.textureRef = file.texture
        obj.prefabSourceId = file.prefabSourceId
        obj.prefabLink = file.prefabLink
        obj.transform.position.set(file.position[0], file.position[1], file.position[2])
        obj.transform.rotation.set(file.rotation[0], file.rotation[1], file.rotation[2])
        obj.transform.scale.set(file.scale[0], file.scale[1], file.scale[2])
        val importedTexture =
            if (geometry?.type == GeometryTypes.MODEL &&
                mesh != null
            ) {
                assets.importedTexture(geometry.path!!, mesh)
            } else {
                null
            }
        val importedNormal =
            if (geometry?.type == GeometryTypes.MODEL &&
                mesh != null
            ) {
                assets.importedNormalTexture(geometry.path!!, mesh)
            } else {
                null
            }
        val components =
            file.components ?: buildList {
                if (mesh !=
                    null
                ) {
                    add(
                        ComponentFile(
                            type = ComponentTypes.MESH_RENDERER,
                            color = listOf(mesh.color.x, mesh.color.y, mesh.color.z),
                            texture =
                                file.texture ?: importedTexture,
                            normalTexture = importedNormal,
                        ),
                    )
                }
                if (mesh != null || file.useGravity) {
                    val half = mesh?.let { Vector3f(it.max).sub(it.min).mul(BOUNDS_HALF) } ?: Vector3f(BOUNDS_HALF)
                    val center = mesh?.let { Vector3f(it.max).add(it.min).mul(BOUNDS_HALF) } ?: Vector3f()
                    add(
                        ComponentFile(
                            type = ComponentTypes.COLLIDER,
                            center = listOf(center.x, center.y, center.z),
                            halfExtents =
                                listOf(
                                    half.x.coerceAtLeast(MINIMUM_COLLIDER_EXTENT),
                                    half.y.coerceAtLeast(MINIMUM_COLLIDER_EXTENT),
                                    half.z.coerceAtLeast(MINIMUM_COLLIDER_EXTENT),
                                ),
                        ),
                    )
                    add(
                        ComponentFile(
                            type = ComponentTypes.RIGID_BODY,
                            body = if (file.useGravity) BodyTypes.DYNAMIC else BodyTypes.STATIC,
                            gravity = file.useGravity,
                        ),
                    )
                }
            }
        obj.setComponents(components)
        obj.component<MeshRenderer>()?.config?.texture?.let {
            obj.texture = assets.texture(it)
            obj.textureRef = it
        }
        obj
            .component<MeshRenderer>()
            ?.config
            ?.normalTexture
            ?.let { obj.normalTexture = assets.normalTexture(it) }
        file.children.forEach { obj.addChild(buildObject(it, assets)) }
        if (file.components == null && file.useGravity) {
            obj.components.add(Interactable())
            // Version 1 simulated entire root hierarchies as one body.
            val min = Vector3f(Float.POSITIVE_INFINITY)
            val max = Vector3f(Float.NEGATIVE_INFINITY)
            var hasBounds = false

            fun collect(
                part: GameObject,
                matrix: org.joml.Matrix4f,
            ) {
                part.mesh?.let {
                    val bounds = Bounds.transform(AABB(it.min, it.max), matrix)
                    min.min(bounds.min)
                    max.max(bounds.max)
                    hasBounds = true
                }
                part.children.forEach { child ->
                    child.components.removeAll { it is Collider || it is RigidBody || it is Interactable }
                    collect(child, org.joml.Matrix4f(matrix).mul(child.transform.getLocalMatrix()))
                }
            }
            collect(obj, org.joml.Matrix4f())
            if (hasBounds) {
                val center = Vector3f(min).add(max).mul(BOUNDS_HALF)
                val half = Vector3f(max).sub(min).mul(BOUNDS_HALF)
                obj.component<Collider>()!!.config =
                    ComponentFile(
                        center = center.toList(),
                        halfExtents =
                            listOf(
                                half.x.coerceAtLeast(MINIMUM_COLLIDER_EXTENT),
                                half.y.coerceAtLeast(MINIMUM_COLLIDER_EXTENT),
                                half.z.coerceAtLeast(MINIMUM_COLLIDER_EXTENT),
                            ),
                    )
            }
        }
        return obj
    }
}
