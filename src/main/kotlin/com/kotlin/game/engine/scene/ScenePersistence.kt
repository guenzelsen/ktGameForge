package com.kotlin.game.engine.scene

import org.joml.Vector3f
import java.util.UUID

object ScenePersistence {
    fun capture(scene: Scene): SceneFile = SceneFile(
        objects = scene.gameObjects.map(::captureObject),
        skybox = scene.skyboxRefs, settings = scene.settings
    )

    fun captureObject(obj: GameObject): ObjectFile = ObjectFile(
        id = obj.id.toString(), name = obj.name,
        position = obj.transform.position.toList(), rotation = obj.transform.rotation.toList(), scale = obj.transform.scale.toList(),
        geometry = obj.geometryRef, texture = obj.textureRef, useGravity = obj.useGravity,
        children = obj.children.map(::captureObject), components = obj.components.map { it.config }
    )

    private fun Vector3f.toList() = listOf(x, y, z)

    /** Build first, then replace the active scene, so a failed load leaves it intact. */
    fun apply(scene: Scene, file: SceneFile, assets: AssetManager) {
        SceneFiles.validate(file)
        val roots = file.objects.map { buildObject(it, assets) }.toMutableList()
        if (file.version == 1) {
            roots.add(GameObject(null, name = "Legacy light", id = UUID.nameUUIDFromBytes("legacy-scene-light".toByteArray())).also {
                it.transform.position.set(10f, 20f, 2f)
                it.components.add(Light(ComponentFile(type = "light", intensity = 2f, range = 100f)))
            })
        }
        val skybox = file.skybox?.let(assets::skybox)
        scene.cleanup()
        scene.gameObjects.clear()
        scene.gameObjects.addAll(roots)
        scene.skybox = skybox
        scene.skyboxRefs = file.skybox
        scene.settings = file.settings ?: SceneSettings()
    }

    fun buildObject(file: ObjectFile, assets: AssetManager): GameObject {
        val mesh = when (file.geometry?.type) {
            "model" -> assets.model(file.geometry.path!!, file.geometry.mesh!!)
            "cube" -> assets.cube()
            "floor" -> assets.floor(file.geometry.size!!)
            else -> null
        }
        val obj = GameObject(mesh, file.texture?.let(assets::texture), file.name, UUID.fromString(file.id))
        obj.geometryRef = file.geometry
        obj.textureRef = file.texture
        obj.transform.position.set(file.position[0], file.position[1], file.position[2])
        obj.transform.rotation.set(file.rotation[0], file.rotation[1], file.rotation[2])
        obj.transform.scale.set(file.scale[0], file.scale[1], file.scale[2])
        obj.useGravity = file.useGravity
        val importedTexture = if (file.geometry?.type == "model" && mesh != null) assets.importedTexture(file.geometry.path!!, mesh) else null
        val components = file.components ?: buildList {
            if (mesh != null) add(ComponentFile(type = "meshRenderer", color = listOf(mesh.color.x, mesh.color.y, mesh.color.z), texture = file.texture ?: importedTexture))
            if (mesh != null || file.useGravity) {
                val half = mesh?.let { Vector3f(it.max).sub(it.min).mul(0.5f) } ?: Vector3f(0.5f)
                val center = mesh?.let { Vector3f(it.max).add(it.min).mul(0.5f) } ?: Vector3f()
                add(ComponentFile(type = "collider", center = listOf(center.x, center.y, center.z), halfExtents = listOf(half.x.coerceAtLeast(0.01f), half.y.coerceAtLeast(0.01f), half.z.coerceAtLeast(0.01f))))
                add(ComponentFile(type = "rigidBody", body = if (file.useGravity) "dynamic" else "static", gravity = file.useGravity))
            }
        }
        obj.setComponents(components)
        obj.component<MeshRenderer>()?.config?.texture?.let { obj.texture = assets.texture(it); obj.textureRef = it }
        file.children.forEach { obj.addChild(buildObject(it, assets)) }
        if (file.components == null && file.useGravity) {
            obj.components.add(Interactable())
            // Version 1 simulated entire root hierarchies as one body.
            val min = Vector3f(Float.POSITIVE_INFINITY)
            val max = Vector3f(Float.NEGATIVE_INFINITY)
            var hasBounds = false
            fun collect(part: GameObject, matrix: org.joml.Matrix4f) {
                part.mesh?.let {
                    val bounds = com.kotlin.game.engine.physics.Bounds.transform(com.kotlin.game.engine.physics.AABB(it.min, it.max), matrix)
                    min.min(bounds.min); max.max(bounds.max); hasBounds = true
                }
                part.children.forEach { child ->
                    child.useGravity = false
                    child.components.removeAll { it is Collider || it is RigidBody || it is Interactable }
                    collect(child, org.joml.Matrix4f(matrix).mul(child.transform.getLocalMatrix()))
                }
            }
            collect(obj, org.joml.Matrix4f())
            if (hasBounds) {
                val center = Vector3f(min).add(max).mul(0.5f)
                val half = Vector3f(max).sub(min).mul(0.5f)
                obj.component<Collider>()!!.config = ComponentFile(center = center.toList(),
                    halfExtents = listOf(half.x.coerceAtLeast(0.01f), half.y.coerceAtLeast(0.01f), half.z.coerceAtLeast(0.01f)))
            }
        }
        return obj
    }
}
