package com.kotlin.game.engine.scene

import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.graphics.Mesh
import com.kotlin.game.engine.graphics.Skybox
import com.kotlin.game.engine.graphics.Texture
import com.kotlin.game.engine.io.ModelLoader
import java.nio.file.Files
import java.nio.file.Path

/** Owns all GPU resources referenced by scene objects. Close after the final scene is discarded. */
class AssetManager : AutoCloseable {
    private val models = HashMap<String, List<Mesh>>()
    private val floors = HashMap<Float, Mesh>()
    private val textures = HashMap<String, Texture>()
    private val skyboxes = HashMap<List<String>, Skybox>()
    private val extracted = Files.createTempDirectory("kotlin-engine-assets-")

    fun model(path: String, mesh: Int): Mesh {
        val parts = models.getOrPut(path) {
            val file = extract(path)
            // Assimp resolves MTL files next to OBJ files.
            if (path.endsWith(".obj", ignoreCase = true)) {
                val mtl = path.substringBeforeLast('.') + ".mtl"
                if (javaClass.getResource("/$mtl") != null) extract(mtl)
            }
            ModelLoader.loadModel(file.toString())
        }
        require(mesh in parts.indices) { "Model '$path' has no mesh $mesh" }
        return parts[mesh]
    }

    fun modelObject(path: String): GameObject {
        model(path, 0)
        return GameObject(null, name = path.substringAfterLast('/').substringBeforeLast('.')).also { root ->
            models.getValue(path).forEachIndexed { index, mesh ->
                root.addChild(GameObject(mesh, name = "Mesh $index").also {
                    it.geometryRef = GeometryFile("model", path, index)
                })
            }
        }
    }

    fun cube(): Mesh = models.getOrPut("builtin:cube") {
        listOf(Mesh(Data.vertices, Data.textCoords, Data.normals, Data.indices))
    }.single()

    fun floor(size: Float): Mesh = floors.getOrPut(size) { Data.generateFloorMesh(size) }
    fun texture(path: String): Texture = textures.getOrPut(path) { Texture(extract(path).toString()) }
    fun skybox(paths: List<String>): Skybox = skyboxes.getOrPut(paths.toList()) { Skybox(paths.map { extract(it).toString() }) }

    private fun extract(path: String): Path {
        SceneFiles.assetPath(path)
        val target = extracted.resolve(path)
        if (Files.exists(target)) return target
        val stream = javaClass.getResourceAsStream("/$path") ?: throw IllegalArgumentException("Missing asset '$path'")
        Files.createDirectories(target.parent)
        stream.use { Files.copy(it, target) }
        return target
    }

    override fun close() {
        models.values.flatten().forEach { it.cleanup() }
        floors.values.forEach { it.cleanup() }
        textures.values.forEach { it.cleanup() }
        skyboxes.values.forEach { it.cleanup() }
        Files.walk(extracted).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }
}
