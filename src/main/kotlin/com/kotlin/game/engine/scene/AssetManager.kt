package com.kotlin.game.engine.scene

import com.kotlin.game.engine.data.Data
import com.kotlin.game.engine.core.port.GraphicsResourceFactory
import com.kotlin.game.engine.core.port.MeshResource
import com.kotlin.game.engine.core.port.SkyboxResource
import com.kotlin.game.engine.core.port.TextureResource
import com.kotlin.game.engine.graphics.MeshData
import com.kotlin.game.engine.io.ModelLoader
import java.nio.file.Files
import java.nio.file.Path

/** Owns all GPU resources referenced by scene objects. Close after the final scene is discarded. */
class AssetManager(private val graphics: GraphicsResourceFactory) : AutoCloseable {
    private val models = HashMap<String, List<MeshResource>>()
    private val floors = HashMap<Float, MeshResource>()
    private val textures = HashMap<String, TextureResource>()
    private val skyboxes = HashMap<List<String>, SkyboxResource>()
    private val extracted = Files.createTempDirectory("kotlin-engine-assets-")

    /** Loads and caches one mesh from a model asset. */
    fun model(path: String, mesh: Int): MeshResource {
        val parts = models.getOrPut(path) {
            val file = extract(path)
            // Assimp resolves MTL files next to OBJ files.
            if (path.endsWith(".obj", ignoreCase = true)) {
                Files.readAllLines(file).filter { it.trim().startsWith("mtllib ") }.forEach { line ->
                    extract(relativeAsset(path, line.trim().substringAfter("mtllib ").trim()))
                }
            }
            uploadMeshes(ModelLoader.loadModel(file.toString()))
        }
        require(mesh in parts.indices) { "Model '$path' has no mesh $mesh" }
        return parts[mesh]
    }

    /** Builds a hierarchy containing every mesh in a model. */
    fun modelObject(path: String): GameObject {
        model(path, 0)
        return GameObject(null, name = path.substringAfterLast('/').substringBeforeLast('.')).also { root ->
            models.getValue(path).forEachIndexed { index, mesh ->
                root.addChild(GameObject(mesh, name = "Mesh $index").also {
                    it.geometryRef = GeometryFile(GeometryTypes.MODEL, path, index)
                    val texturePath = mesh.importedTexture?.let { reference -> relativeAsset(path, reference) }
                    it.textureRef = texturePath; it.texture = texturePath?.let(::texture)
                    val center = org.joml.Vector3f(mesh.min).add(mesh.max).mul(0.5f)
                    val half = org.joml.Vector3f(mesh.max).sub(mesh.min).mul(0.5f)
                    it.setComponents(listOf(ComponentFile(type = ComponentTypes.MESH_RENDERER, texture = texturePath, color = listOf(mesh.color.x, mesh.color.y, mesh.color.z)),
                        ComponentFile(type = ComponentTypes.COLLIDER, center = listOf(center.x, center.y, center.z), halfExtents = listOf(half.x.coerceAtLeast(0.01f), half.y.coerceAtLeast(0.01f), half.z.coerceAtLeast(0.01f)))))
                })
            }
        }
    }

    /** Returns the cached built-in cube mesh. */
    fun cube(): MeshResource = models.getOrPut("builtin:cube") {
        listOf(graphics.createMesh(MeshData(Data.vertices, Data.textCoords, Data.normals, Data.indices)))
    }.single()

    /** Returns a cached floor mesh of the requested size. */
    fun floor(size: Float): MeshResource = floors.getOrPut(size) { graphics.createMesh(Data.generateFloorMesh(size)) }
    /** Loads and caches a texture asset. */
    fun texture(path: String): TextureResource = textures.getOrPut(path) { graphics.createTexture(extract(path).toString()) }
    /** Loads and caches the six faces of a skybox. */
    fun skybox(paths: List<String>): SkyboxResource = skyboxes.getOrPut(paths.toList()) { graphics.createSkybox(paths.map { extract(it).toString() }) }

    /** Resolves a model material texture to an asset path. */
    fun importedTexture(modelPath: String, mesh: MeshResource): String? = mesh.importedTexture?.let { relativeAsset(modelPath, it) }

    private fun uploadMeshes(data: List<MeshData>): List<MeshResource> {
        val uploaded = ArrayList<MeshResource>(data.size)
        try {
            data.forEach { uploaded.add(graphics.createMesh(it)) }
            return uploaded
        } catch (error: Throwable) {
            uploaded.forEach { it.close() }
            throw error
        }
    }

    private fun relativeAsset(base: String, reference: String): String {
        val path = (Path.of(base).parent ?: Path.of("")).resolve(reference.replace('\\', '/')).normalize().toString().replace('\\', '/')
        return SceneFiles.assetPath(path)
    }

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
        models.values.flatten().forEach { it.close() }
        floors.values.forEach { it.close() }
        textures.values.forEach { it.close() }
        skyboxes.values.forEach { it.close() }
        Files.walk(extracted).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }
}
