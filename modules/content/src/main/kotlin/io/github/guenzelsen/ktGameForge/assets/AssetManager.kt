package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.data.Data
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.MeshRenderer
import io.github.guenzelsen.ktGameForge.scene.Scene
import java.nio.file.Path

/** Owns all GPU resources referenced by scene objects. Close after the final scene is discarded. */
class AssetManager(
    private val graphics: GraphicsResourceFactory,
) : AutoCloseable {
    private val models = HashMap<String, List<MeshResource>>()
    private val meshNames = HashMap<String, List<String>>()
    private val previews = HashMap<String, List<MeshData>>()
    private val floors = HashMap<Float, MeshResource>()
    private val textures = HashMap<TextureKey, TextureResource>()
    private val normalMaps = HashMap<String, TextureResource>()
    private val skyboxes = HashMap<List<String>, SkyboxResource>()
    private val retiredMeshes = HashSet<MeshResource>()
    private val retiredTextures = HashSet<TextureResource>()
    private val source = AssetSource()
    var project: Project?
        get() = source.project
        set(value) {
            source.project = value
        }

    /** A colour texture has separate copies for materials that read its alpha and for those that ignore it. */
    private data class TextureKey(
        val asset: String,
        val usesAlpha: Boolean,
    )

    private fun key(reference: String): String = source.key(reference)

    /** Loads and caches one mesh from a model asset. */
    fun model(
        path: String,
        mesh: Int,
        meshName: String? = null,
    ): MeshResource {
        val cacheKey = key(path)
        val parts =
            models.getOrPut(cacheKey) {
                val data = source.model(path)
                val names = stableMeshNames(data)
                val recorded = if (path.startsWith("asset:")) project!!.asset(path.removePrefix("asset:")).meshNames else emptyList()
                require(!path.startsWith("asset:") || recorded == names) { "Model meshes changed for '$path'; reimport explicitly" }
                meshNames[cacheKey] = names
                uploadMeshes(data).also { previews[cacheKey] = data }
            }
        val index = if (meshName == null) mesh else meshNames.getValue(cacheKey).indexOf(meshName)
        require(index in parts.indices) { "Model '$path' has no mesh '${meshName ?: mesh}'" }
        return parts[index]
    }

    /** The file behind a bundled path or project asset reference, for data this manager does not upload. */
    fun file(reference: String): Path = source.file(reference)

    /** Returns stable mesh names in source order after loading a model. */
    fun modelNames(path: String): List<String> {
        model(path, 0)
        return meshNames.getValue(key(path))
    }

    /** Returns CPU geometry for an editor preview without creating additional GPU resources. */
    fun modelPreview(path: String): List<MeshData> {
        model(path, 0)
        return previews.getValue(key(path))
    }

    /** Builds a hierarchy containing every mesh in a model. */
    fun modelObject(path: String): GameObject {
        model(path, 0)
        val name =
            if (path.startsWith(
                    "asset:",
                )
            ) {
                project!!.asset(path.removePrefix("asset:")).name
            } else {
                path.substringAfterLast('/').substringBeforeLast('.')
            }
        return GameObject(null, name = name).also { root ->
            val cacheKey = key(path)
            models.getValue(cacheKey).forEachIndexed { index, mesh ->
                root.addChild(
                    GameObject(mesh, name = "Mesh $index").also {
                        it.geometryRef =
                            GeometryFile(
                                GeometryTypes.MODEL,
                                path,
                                index,
                                meshName = if (path.startsWith("asset:")) meshNames.getValue(cacheKey)[index] else null,
                            )
                        val texturePath = importedTexture(path, mesh)
                        it.textureRef = texturePath
                        it.texture = texturePath?.let { path -> texture(path, mesh.importedAlpha.mode) }
                        val normalPath = importedNormalTexture(path, mesh)
                        val center =
                            org.joml
                                .Vector3f(mesh.min)
                                .add(mesh.max)
                                .mul(0.5f)
                        val half =
                            org.joml
                                .Vector3f(mesh.max)
                                .sub(mesh.min)
                                .mul(0.5f)
                        it.setComponents(
                            listOf(
                                ComponentFile(
                                    type = ComponentTypes.MESH_RENDERER,
                                    texture = texturePath,
                                    normalTexture = normalPath,
                                    color = listOf(mesh.color.x, mesh.color.y, mesh.color.z),
                                    alphaMode = mesh.importedAlpha.mode,
                                    alphaCutoff = mesh.importedAlpha.cutoff,
                                    opacity = mesh.importedAlpha.opacity,
                                ),
                                ComponentFile(
                                    type = ComponentTypes.COLLIDER,
                                    center = listOf(center.x, center.y, center.z),
                                    halfExtents =
                                        listOf(
                                            half.x.coerceAtLeast(0.01f),
                                            half.y.coerceAtLeast(0.01f),
                                            half.z.coerceAtLeast(0.01f),
                                        ),
                                ),
                            ),
                        )
                    },
                )
            }
        }
    }

    /** Returns the cached built-in cube mesh. */
    fun cube(): MeshResource =
        models
            .getOrPut("builtin:cube") {
                listOf(graphics.createMesh(MeshData(Data.vertices, Data.textCoords, Data.normals, Data.indices)))
            }.single()

    /** Returns the cached built-in ramp mesh, which matches a ramp collider with half-extents 0.5. */
    fun wedge(): MeshResource =
        models
            .getOrPut("builtin:wedge") {
                listOf(graphics.createMesh(Data.generateWedgeMesh()))
            }.single()

    /** Returns a cached floor mesh of the requested size. */
    fun floor(size: Float): MeshResource = floors.getOrPut(size) { graphics.createMesh(Data.generateFloorMesh(size)) }

    /** Loads and caches a texture asset for materials with [alphaMode]. */
    fun texture(
        path: String,
        alphaMode: AlphaMode = AlphaMode.OPAQUE,
    ): TextureResource = textures.getOrPut(TextureKey(key(path), alphaMode.usesAlpha)) { createTexture(path, alphaMode.usesAlpha) }

    /** Gives [obj] the copy of its texture that suits its material; call after its texture or alpha mode changed. */
    fun refreshTexture(obj: GameObject) {
        obj.textureRef?.let { obj.texture = texture(it, alphaMode(obj)) }
    }

    private fun alphaMode(obj: GameObject): AlphaMode = obj.component<MeshRenderer>()?.config?.alphaMode ?: AlphaMode.OPAQUE

    /** Loads and caches a tangent-space normal map, which backends keep out of sRGB decoding. */
    fun normalTexture(path: String): TextureResource = normalMaps.getOrPut(key(path)) { createNormalMap(path) }

    private fun createTexture(
        reference: String,
        usesAlpha: Boolean,
    ) = graphics.createTexture(source.file(reference).toString(), filter(reference), usesAlpha)

    private fun createNormalMap(reference: String) = graphics.createNormalMap(source.file(reference).toString(), filter(reference))

    /** The magnification filter set on a project texture; bundled textures are pixelated. */
    private fun filter(reference: String): TextureFilter {
        val id = reference.removePrefix("asset:").takeIf { reference.startsWith("asset:") } ?: return TextureFilter.PIXELATED
        return TextureImportOptions.filter(requireNotNull(project).asset(id).settings)
    }

    /** Loads and caches the six faces of a skybox. */
    fun skybox(paths: List<String>): SkyboxResource = skyboxes.getOrPut(paths.map(::key)) { graphics.createSkybox(paths.map { source.file(it).toString() }) }

    /** Resolves a model's normal map to an asset path. */
    fun importedNormalTexture(
        modelPath: String,
        mesh: MeshResource,
    ): String? = mesh.importedNormalTexture?.let { source.importedTexture(modelPath, it) }

    /** Resolves a model material texture to an asset path. */
    fun importedTexture(
        modelPath: String,
        mesh: MeshResource,
    ): String? = mesh.importedTexture?.let { source.importedTexture(modelPath, it) }

    /**
     * Replaces live resources only after loading and uploading the complete asset succeeds. Call on the graphics thread.
     * Returns warnings about imported data that is stored but not rendered yet (metallic-roughness and emissive maps).
     */
    fun reimport(
        reference: String,
        scene: Scene,
    ): List<String> {
        require(reference.startsWith("asset:")) { "Reimport needs a project asset" }
        val active = requireNotNull(project)
        val asset = active.asset(reference.removePrefix("asset:"))
        val cacheKey = key(reference)
        if (asset.type == ProjectFiles.TEXTURE) {
            val usedAsNormalMap = normalMaps.containsKey(cacheKey)
            // A texture that is only a normal map has no colour copy to replace; uploading one would leak it.
            val copies =
                textures.keys
                    .filter { it.asset == cacheKey }
                    .ifEmpty { if (usedAsNormalMap) emptyList() else listOf(TextureKey(cacheKey, usesAlpha = false)) }
            val replacements = HashMap<TextureKey, TextureResource>()
            val normalReplacement =
                try {
                    copies.forEach { replacements[it] = createTexture(reference, it.usesAlpha) }
                    if (usedAsNormalMap) createNormalMap(reference) else null
                } catch (error: Throwable) {
                    replacements.values.forEach { it.close() }
                    throw error
                }
            replacements.forEach { (copy, replacement) -> textures.put(copy, replacement)?.let(retiredTextures::add) }
            if (replacements.isNotEmpty()) {
                scene
                    .objects()
                    .filter { it.textureRef == reference || it.component<MeshRenderer>()?.config?.texture == reference }
                    .forEach { it.texture = texture(reference, alphaMode(it)) }
            }
            if (normalReplacement != null) {
                normalMaps.put(cacheKey, normalReplacement)?.let(retiredTextures::add)
                scene
                    .objects()
                    .filter { it.component<MeshRenderer>()?.config?.normalTexture == reference }
                    .forEach { it.normalTexture = normalReplacement }
            }
            collectUnused(scene)
            return emptyList()
        } else {
            val loaded = source.scene(reference)
            val data = loaded.meshes
            val names = stableMeshNames(data)
            val oldNames = asset.meshNames
            require(names.containsAll(oldNames)) {
                "Model meshes removed or renamed in '${asset.name}': expected $oldNames, found $names"
            }
            val affected = scene.objects().filter { it.geometryRef?.path == reference }
            require(
                oldNames == names ||
                    affected.all {
                        it.geometryRef?.meshName != null
                    },
            ) { "Model mesh order changed but a scene reference has no mesh name" }
            active.catalogTextures(asset, loaded)
            val materialUpdates =
                affected.map { obj ->
                    val geometry = obj.geometryRef!!
                    val index = geometry.meshName?.let(names::indexOf) ?: geometry.mesh!!
                    val newTexture = data[index].importedTexture?.let { source.importedTexture(reference, it) }
                    newTexture?.let { source.file(it) }
                    val oldTexture = obj.mesh?.importedTexture?.let { source.importedTexture(reference, it) }
                    val oldColor = obj.mesh?.color?.let { listOf(it.x, it.y, it.z) }
                    val newNormal = data[index].material?.normalTexture?.let { source.importedTexture(reference, it) }
                    newNormal?.let { source.file(it) }
                    val oldNormal = obj.mesh?.importedNormalTexture?.let { source.importedTexture(reference, it) }
                    val newAlpha = data[index].material?.alpha ?: MaterialAlpha()
                    MaterialUpdate(
                        obj,
                        oldTexture to newTexture,
                        oldColor to listOf(data[index].color.x, data[index].color.y, data[index].color.z),
                        oldNormal to newNormal,
                        obj.mesh?.importedAlpha to newAlpha,
                    )
                }
            val preparedNormals =
                materialUpdates
                    .mapNotNull { (_, _, _, normals, _) ->
                        val (old, new) = normals
                        if (new != null && new != old) new else null
                    }.distinct()
                    .associateWith(::normalTexture)
            val preparedTextures = materialUpdates.map(::updatedTexture)
            val replacement = uploadMeshes(data)
            val previous = models.put(cacheKey, replacement)
            meshNames[cacheKey] = names
            previews[cacheKey] = data
            affected.forEach { obj ->
                val geometry = obj.geometryRef!!
                val index = geometry.meshName?.let(names::indexOf) ?: geometry.mesh!!
                obj.mesh = replacement[index]
            }
            materialUpdates.forEachIndexed { index, (obj, textures, colors, normals, alphas) ->
                val (old, new) = textures
                val (oldNormal, newNormal) = normals
                if (oldNormal != newNormal && obj.component<MeshRenderer>()?.config?.normalTexture == oldNormal) {
                    obj.normalTexture = newNormal?.let { preparedNormals[it] ?: normalTexture(it) }
                }
                if (old != new && obj.textureRef == old) obj.textureRef = new
                obj.texture = preparedTextures[index]
                obj.component<MeshRenderer>()?.let { renderer ->
                    var config = renderer.config
                    if (old != new && config.texture == old) config = config.copy(texture = new)
                    if (oldNormal != newNormal && config.normalTexture == oldNormal) config = config.copy(normalTexture = newNormal)
                    if (config.color == colors.first) config = config.copy(color = colors.second)
                    // Like the colour, settings changed by hand are kept.
                    if (importedAlphaKept(config, alphas.first)) {
                        val (mode, cutoff, opacity) = alphas.second
                        config = config.copy(alphaMode = mode, alphaCutoff = cutoff, opacity = opacity)
                    }
                    renderer.config = config
                }
            }
            if (previous != null) retiredMeshes.addAll(previous)
            active.replace(asset.copy(meshNames = names))
            active.syncPrefab(active.asset(asset.id), loaded)
            collectUnused(scene)
            return loaded.warnings
        }
    }

    /** The texture an object gets from a model reimport, loaded if needed. */
    private fun updatedTexture(update: MaterialUpdate): TextureResource? {
        val (obj, textures, _, _, alphas) = update
        val (old, new) = textures
        val config = obj.component<MeshRenderer>()?.config
        val reference = if (old != new && obj.textureRef == old) new else obj.textureRef
        val mode = if (config != null && importedAlphaKept(config, alphas.first)) alphas.second.mode else alphaMode(obj)
        if (reference == obj.textureRef && mode == alphaMode(obj)) return obj.texture
        return reference?.let { texture(it, mode) }
    }

    /** Whether the transparency settings are still those imported with the model. */
    private fun importedAlphaKept(
        config: ComponentFile,
        imported: MaterialAlpha?,
    ): Boolean = MaterialAlpha(config.alphaMode, config.alphaCutoff, config.opacity) == imported

    /** What a model reimport changes on one object: texture, tint colour, normal map and transparency, old to new. */
    private data class MaterialUpdate(
        val obj: GameObject,
        val textures: Pair<String?, String?>,
        val colors: Pair<List<Float>?, List<Float>>,
        val normals: Pair<String?, String?>,
        val alphas: Pair<MaterialAlpha?, MaterialAlpha>,
    )

    /** Releases replaced resources after the last active scene reference disappears. */
    fun collectUnused(scene: Scene) {
        val objects = scene.objects()
        retiredMeshes.removeIf { old ->
            if (objects.any { it.mesh === old }) {
                false
            } else {
                old.close()
                true
            }
        }
        retiredTextures.removeIf { old ->
            if (objects.any { it.texture === old || it.normalTexture === old }) {
                false
            } else {
                old.close()
                true
            }
        }
    }

    /** Drops cached resources from a project after its scene has been replaced. */
    fun releaseProject(
        previous: Project,
        scene: Scene,
    ) {
        val prefix = "${previous.root}:asset:"
        models.keys.filter { it.startsWith(prefix) }.forEach { key ->
            retiredMeshes.addAll(models.remove(key).orEmpty())
            meshNames.remove(key)
            previews.remove(key)
        }
        textures.keys.filter { it.asset.startsWith(prefix) }.forEach { key ->
            textures.remove(key)?.let(retiredTextures::add)
        }
        normalMaps.keys.filter { it.startsWith(prefix) }.forEach { key ->
            normalMaps.remove(key)?.let(retiredTextures::add)
        }
        skyboxes.keys.filter { paths -> paths.any { it.startsWith(prefix) } }.forEach { key ->
            skyboxes.remove(key)?.close()
        }
        collectUnused(scene)
    }

    private fun stableMeshNames(data: List<MeshData>): List<String> {
        require(data.isNotEmpty()) { "Model contains no meshes" }
        require(
            data.size == 1 || data.all { it.name.isNotBlank() },
        ) { "Model has unnamed meshes; reimport would make mesh references ambiguous" }
        val names = data.map { mesh -> mesh.name.ifBlank { "mesh" } }
        require(names.distinct().size == names.size) { "Model has ambiguous mesh names: $names" }
        return names
    }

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

    override fun close() {
        models.values.flatten().forEach { it.close() }
        floors.values.forEach { it.close() }
        textures.values.forEach { it.close() }
        normalMaps.values.forEach { it.close() }
        retiredMeshes.forEach { it.close() }
        retiredTextures.forEach { it.close() }
        skyboxes.values.forEach { it.close() }
        source.close()
    }
}
