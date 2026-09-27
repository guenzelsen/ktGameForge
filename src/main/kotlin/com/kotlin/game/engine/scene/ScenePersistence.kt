package com.kotlin.game.engine.scene

import org.joml.Vector3f
import java.util.UUID

object ScenePersistence {
    fun capture(scene: Scene): SceneFile = SceneFile(
        objects = scene.gameObjects.map(::captureObject),
        skybox = scene.skyboxRefs
    )

    private fun captureObject(obj: GameObject): ObjectFile = ObjectFile(
        id = obj.id.toString(), name = obj.name,
        position = obj.transform.position.toList(), rotation = obj.transform.rotation.toList(), scale = obj.transform.scale.toList(),
        geometry = obj.geometryRef, texture = obj.textureRef, useGravity = obj.useGravity,
        children = obj.children.map(::captureObject)
    )

    private fun Vector3f.toList() = listOf(x, y, z)

    /** Build first, then replace the active scene, so a failed load leaves it intact. */
    fun apply(scene: Scene, file: SceneFile, assets: AssetManager) {
        SceneFiles.validate(file)
        val roots = file.objects.map { buildObject(it, assets) }
        val skybox = file.skybox?.let(assets::skybox)
        scene.gameObjects.clear()
        scene.gameObjects.addAll(roots)
        scene.skybox = skybox
        scene.skyboxRefs = file.skybox
    }

    private fun buildObject(file: ObjectFile, assets: AssetManager): GameObject {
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
        file.children.forEach { obj.addChild(buildObject(it, assets)) }
        return obj
    }
}
