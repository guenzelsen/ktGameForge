package io.github.guenzelsen.ktGameForge.io

import io.github.guenzelsen.ktGameForge.animation.AnimationClip
import io.github.guenzelsen.ktGameForge.animation.Interpolation
import io.github.guenzelsen.ktGameForge.animation.Keyframe
import io.github.guenzelsen.ktGameForge.animation.Track
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.assimp.AIAnimation
import org.lwjgl.assimp.AIColor4D
import org.lwjgl.assimp.AIMaterial
import org.lwjgl.assimp.AIMesh
import org.lwjgl.assimp.AINode
import org.lwjgl.assimp.AINodeAnim
import org.lwjgl.assimp.AIScene
import org.lwjgl.assimp.AIString
import org.lwjgl.assimp.AITexture
import org.lwjgl.assimp.Assimp
import org.lwjgl.system.MemoryStack
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/** Imports model meshes and node hierarchies using Assimp. */
object ModelLoader {
    private const val GLTF_ALPHA_MODE = "\$mat.gltf.alphaMode"
    private const val GLTF_ALPHA_CUTOFF = "\$mat.gltf.alphaCutoff"
    private const val DIFFUSE_TEXTURE_INDEX = 0
    private const val PRIMARY_UV_CHANNEL = 0
    private const val DEFAULT_COLOR_CHANNEL = 1f
    private const val EMBEDDED_TEXTURE_PREFIX = "*"
    private const val EMBEDDED_DIRECTORY_SUFFIX = ".textures"
    private const val DEFAULT_EMBEDDED_EXTENSION = "png"
    private const val NODE_PATH_SEPARATOR = "/"
    private const val MESH_SUFFIX_SEPARATOR = ":"
    private const val DUPLICATE_MARKER = "#"
    private const val DEFAULT_TICKS_PER_SECOND = 25.0
    private const val DEFAULT_ANIMATION_NAME = "animation"
    private const val MINIMUM_CLIP_SECONDS = 0.001f
    private const val GLTF_STEP = "STEP"
    private const val GLTF_CUBIC = "CUBICSPLINE"
    private const val PATH_POSITION = "translation"
    private const val PATH_ROTATION = "rotation"
    private const val PATH_SCALE = "scale"
    private const val SHEAR_TOLERANCE = 1e-3f
    private const val MATRIX_SIZE = 16
    private const val SRGB_LINEAR_CUTOFF = 0.0031308f
    private const val SRGB_LINEAR_SLOPE = 12.92f
    private const val SRGB_SCALE = 1.055f
    private const val SRGB_OFFSET = 0.055f
    private const val SRGB_GAMMA = 2.4
    private val NODE_FORMATS = setOf("gltf", "glb")

    private val IMPORT_FLAGS =
        Assimp.aiProcess_Triangulate or
            Assimp.aiProcess_GenNormals or
            Assimp.aiProcess_JoinIdenticalVertices

    /** Returns true when [filePath] has a node-based format (glTF) whose hierarchy should be imported. */
    fun isNodeFormat(filePath: String): Boolean = File(filePath).extension.lowercase() in NODE_FORMATS

    /** Imports all meshes from a model asset as a flat list. */
    fun loadModel(filePath: String): List<MeshData> = loadScene(filePath).meshes

    /**
     * Imports a model with its node hierarchy. Node-based formats get transforms, stable node paths and
     * one mesh entry per node; other formats yield a flat list of meshes under no nodes.
     * Embedded textures are extracted next to the model file.
     */
    fun loadScene(
        filePath: String,
        settings: ImportSettings = ImportSettings(),
    ): ModelScene {
        val file = File(filePath)
        if (!file.exists()) {
            throw RuntimeException("Model file not found: $filePath")
        }

        val scene =
            Assimp.aiImportFile(filePath, IMPORT_FLAGS)
                ?: throw RuntimeException("Assimp Error: ${Assimp.aiGetErrorString()}")
        try {
            val root = scene.mRootNode() ?: throw RuntimeException("Assimp scene has no root node: $filePath")
            val warnings = ArrayList<String>()
            val materials = readMaterials(scene, file.toPath(), warnings, isNodeFormat(filePath))
            val sourceMeshes = ArrayList<MeshData>()
            val meshCount = scene.mMeshes()?.remaining() ?: 0
            for (i in 0 until meshCount) {
                val aiMesh = AIMesh.create(scene.mMeshes()!!.get(i))
                val material = materials.getOrNull(aiMesh.mMaterialIndex())
                sourceMeshes.add(
                    processMesh(aiMesh, material?.color ?: Vector3f(DEFAULT_COLOR_CHANNEL)).copy(
                        importedTexture = material?.diffuseTexture,
                        name = aiMesh.mName().dataString(),
                        material = material?.maps,
                    ),
                )
            }
            if (!isNodeFormat(filePath)) return ModelScene(emptyList(), sourceMeshes, warnings.distinct())

            val nodes = ArrayList<ModelNode>()
            val meshes = ArrayList<MeshData>()
            val adjustment = rootAdjustment(settings)
            val rawNames = HashMap<String, MutableList<String>>()
            collectNodes(root, null, adjustment, sourceMeshes, nodes, meshes, rawNames = rawNames)
            val clips = readAnimations(scene, file.toPath(), nodes.first().path, rawNames, !adjustment.equals(Matrix4f(), 0f), warnings)
            return ModelScene(nodes, meshes, warnings.distinct(), hierarchical = true, clips = clips)
        } finally {
            Assimp.aiReleaseImport(scene)
        }
    }

    /**
     * Interpolation for one channel path. [modes] is null when the glTF document could not be read, and a missing entry
     * means the channel could not be matched (for example an unnamed node); both fall back to linear with a warning.
     */
    private fun interpolationOf(
        modes: Map<Triple<Int, String, String>, String>?,
        key: Triple<Int, String, String>,
        what: String,
        warnings: MutableList<String>,
    ): Interpolation {
        if (modes == null || key !in modes) {
            warnings.add("Animation $what: sampler interpolation unavailable; imported as linear")
            return Interpolation.LINEAR
        }
        return interpolationOf(modes.getValue(key), what, warnings)
    }

    private fun interpolationOf(
        mode: String?,
        what: String,
        warnings: MutableList<String>,
    ): Interpolation =
        when (mode) {
            GLTF_STEP -> Interpolation.STEP
            GLTF_CUBIC -> {
                warnings.add("Animation $what uses cubic spline interpolation; imported as linear")
                Interpolation.LINEAR
            }
            else -> Interpolation.LINEAR
        }

    /**
     * Reads node animations. Channels are matched to nodes by name; a name shared by several nodes is ambiguous and
     * skipped, as are morph/weight animations. Channels with a single key only restate the rest pose and are dropped.
     */
    private fun readAnimations(
        scene: org.lwjgl.assimp.AIScene,
        model: java.nio.file.Path,
        rootPath: String,
        rawNames: Map<String, List<String>>,
        rootAdjusted: Boolean,
        warnings: MutableList<String>,
    ): List<AnimationClip> {
        val animations = scene.mAnimations() ?: return emptyList()
        // Assimp does not report step interpolation, so the sampler modes come from the glTF document itself.
        val modes =
            try {
                GltfJson.interpolations(model)
            } catch (error: RuntimeException) {
                null
            }
        val clips = ArrayList<AnimationClip>()
        for (i in 0 until scene.mNumAnimations()) {
            val animation = AIAnimation.create(animations.get(i))
            val name = animation.mName().dataString().ifBlank { "$DEFAULT_ANIMATION_NAME$i" }
            val ticks = animation.mTicksPerSecond().takeIf { it > 0.0 } ?: DEFAULT_TICKS_PER_SECOND

            fun seconds(time: Double) = (time / ticks).toFloat()
            val tracks = ArrayList<Track>()
            val channels = animation.mChannels()
            var duration = 0f
            for (c in 0 until animation.mNumChannels()) {
                val channel = AINodeAnim.create(channels!!.get(c))
                val nodeName = channel.mNodeName().dataString()
                val paths = rawNames[nodeName]
                if (paths == null) {
                    warnings.add("Animation '$name' targets unknown node '$nodeName'")
                    continue
                }
                if (paths.size > 1) {
                    warnings.add("Animation '$name' targets node '$nodeName', whose name is not unique")
                    continue
                }
                val path = paths.single()
                val what = "'$name' on '$nodeName'"
                val position = ArrayList<Keyframe>()
                val rotation = ArrayList<Keyframe>()
                val scale = ArrayList<Keyframe>()
                val positionMode = interpolationOf(modes, Triple(i, nodeName, PATH_POSITION), what, warnings)
                val rotationMode = interpolationOf(modes, Triple(i, nodeName, PATH_ROTATION), what, warnings)
                val scaleMode = interpolationOf(modes, Triple(i, nodeName, PATH_SCALE), what, warnings)
                channel.mPositionKeys()?.let { keys ->
                    for (k in 0 until channel.mNumPositionKeys()) {
                        keys.get(k).let {
                            position.add(
                                Keyframe(seconds(it.mTime()), listOf(it.mValue().x(), it.mValue().y(), it.mValue().z()), positionMode),
                            )
                        }
                    }
                }
                channel.mRotationKeys()?.let { keys ->
                    for (k in 0 until channel.mNumRotationKeys()) {
                        keys.get(k).let {
                            val q = it.mValue()
                            rotation.add(Keyframe(seconds(it.mTime()), listOf(q.x(), q.y(), q.z(), q.w()), rotationMode))
                        }
                    }
                }
                channel.mScalingKeys()?.let { keys ->
                    for (k in 0 until channel.mNumScalingKeys()) {
                        keys.get(k).let {
                            scale.add(Keyframe(seconds(it.mTime()), listOf(it.mValue().x(), it.mValue().y(), it.mValue().z()), scaleMode))
                        }
                    }
                }
                val moving = listOf(position, rotation, scale).map { it.size > 1 }
                if (moving.none { it }) continue
                if (path == rootPath && rootAdjusted) {
                    warnings.add("Animation $what moves the root node, which the import scale or up axis changes; channel skipped")
                    continue
                }

                fun keep(keys: List<Keyframe>) =
                    if (keys.size >
                        1
                    ) {
                        keys.groupBy { it.time }.map { it.value.last() }.sortedBy { it.time }
                    } else {
                        emptyList()
                    }
                val track =
                    Track(path.removePrefix(rootPath).removePrefix(NODE_PATH_SEPARATOR), keep(position), keep(rotation), keep(scale))
                duration = maxOf(duration, (track.position + track.rotation + track.scale).maxOf { it.time })
                tracks.add(track)
            }
            if (tracks.isEmpty()) continue
            val declared = seconds(animation.mDuration())
            clips.add(AnimationClip(name, maxOf(duration, declared).coerceAtLeast(MINIMUM_CLIP_SECONDS), tracks))
        }
        val unique = clips.groupBy { it.name }
        return clips.mapIndexed { index, clip ->
            if (unique.getValue(clip.name).size >
                1
            ) {
                clip.copy(name = "${clip.name}#${index + 1}")
            } else {
                clip
            }
        }
    }

    private class LoadedMaterial(
        val color: Vector3f,
        val diffuseTexture: String?,
        val maps: MaterialData?,
    )

    private fun rootAdjustment(settings: ImportSettings): Matrix4f {
        val matrix = Matrix4f().scale(settings.scale)
        if (settings.upAxis == UpAxis.Z) matrix.rotateX(Math.toRadians(-90.0).toFloat())
        return matrix
    }

    private fun collectNodes(
        node: AINode,
        parentPath: String?,
        adjustment: Matrix4f,
        source: List<MeshData>,
        nodes: MutableList<ModelNode>,
        meshes: MutableList<MeshData>,
        siblingNames: MutableMap<String, Int> = HashMap(),
        rawNames: MutableMap<String, MutableList<String>> = HashMap(),
    ) {
        val rawName = node.mName().dataString().ifBlank { "node" }
        val duplicates = siblingNames.merge(rawName, 1, Int::plus)!!
        val name = if (duplicates > 1) "$rawName$DUPLICATE_MARKER$duplicates" else rawName
        val path = if (parentPath == null) name else "$parentPath$NODE_PATH_SEPARATOR$name"
        rawNames.getOrPut(rawName) { ArrayList() }.add(path)
        var local = toMatrix(node.mTransformation())
        if (parentPath == null) local = Matrix4f(adjustment).mul(local)
        val (position, rotation, scale) = decompose(local, path)

        val meshIndices = ArrayList<Int>()
        val aiMeshes = node.mMeshes()
        val count = node.mNumMeshes()
        for (k in 0 until count) {
            val meshName = if (count > 1) "$path$MESH_SUFFIX_SEPARATOR$k" else path
            meshIndices.add(meshes.size)
            meshes.add(source[aiMeshes!!.get(k)].copy(name = meshName))
        }
        nodes.add(ModelNode(path, name, parentPath, position, rotation, scale, meshIndices))

        val children = node.mChildren()
        val childNames = HashMap<String, Int>()
        for (i in 0 until node.mNumChildren()) {
            collectNodes(AINode.create(children!!.get(i)), path, adjustment, source, nodes, meshes, childNames, rawNames)
        }
    }

    private fun toMatrix(m: org.lwjgl.assimp.AIMatrix4x4): Matrix4f =
        Matrix4f(
            m.a1(),
            m.b1(),
            m.c1(),
            m.d1(),
            m.a2(),
            m.b2(),
            m.c2(),
            m.d2(),
            m.a3(),
            m.b3(),
            m.c3(),
            m.d3(),
            m.a4(),
            m.b4(),
            m.c4(),
            m.d4(),
        )

    private fun decompose(
        matrix: Matrix4f,
        path: String,
    ): Triple<Vector3f, Vector3f, Vector3f> {
        val position = matrix.getTranslation(Vector3f())
        val scale = matrix.getScale(Vector3f())
        // A mirrored node (negative determinant) is represented by flipping one scale axis.
        if (matrix.determinant() < 0f) scale.x = -scale.x
        val rotation = Quaternionf()
        Matrix4f(matrix).scale(if (scale.x < 0f) -1f else 1f, 1f, 1f).getUnnormalizedRotation(rotation).normalize()
        val euler = rotation.getEulerAnglesXYZ(Vector3f())
        val degrees =
            Vector3f(
                Math.toDegrees(euler.x.toDouble()).toFloat(),
                Math.toDegrees(euler.y.toDouble()).toFloat(),
                Math.toDegrees(euler.z.toDouble()).toFloat(),
            )
        val rebuilt =
            Matrix4f()
                .translate(position)
                .rotateX(euler.x)
                .rotateY(euler.y)
                .rotateZ(euler.z)
                .scale(scale)
        val a = FloatArray(MATRIX_SIZE).also(matrix::get)
        val b = FloatArray(MATRIX_SIZE).also(rebuilt::get)
        val tolerance = SHEAR_TOLERANCE * maxOf(1f, scale.x, scale.y, scale.z)
        require(a.indices.all { kotlin.math.abs(a[it] - b[it]) <= tolerance }) {
            "Node '$path' has a transform with shear, which cannot be represented"
        }
        return Triple(position, degrees, scale)
    }

    private fun readMaterials(
        scene: AIScene,
        modelFile: Path,
        warnings: MutableList<String>,
        linearColors: Boolean,
    ): List<LoadedMaterial> {
        val result = ArrayList<LoadedMaterial>()
        for (i in 0 until scene.mNumMaterials()) {
            val material = AIMaterial.create(scene.mMaterials()!!.get(i))
            val diffuse =
                texture(scene, material, Assimp.aiTextureType_DIFFUSE, modelFile)
                    ?: texture(scene, material, Assimp.aiTextureType_BASE_COLOR, modelFile)
            val normal = texture(scene, material, Assimp.aiTextureType_NORMALS, modelFile)
            val metallicRoughness =
                texture(scene, material, Assimp.aiTextureType_METALNESS, modelFile)
                    ?: texture(scene, material, Assimp.aiTextureType_UNKNOWN, modelFile)
            val emissive = texture(scene, material, Assimp.aiTextureType_EMISSIVE, modelFile)
            val emissiveFactor =
                color(material, Assimp.AI_MATKEY_COLOR_EMISSIVE)
                    ?.takeIf { it.x > 0f || it.y > 0f || it.z > 0f }
            val alpha = if (linearColors) gltfAlpha(material) else MaterialAlpha()
            val maps =
                MaterialData(normal, metallicRoughness, emissive, emissiveFactor, alpha)
                    .takeIf {
                        normal != null ||
                            metallicRoughness != null ||
                            emissive != null ||
                            emissiveFactor != null ||
                            alpha != MaterialAlpha()
                    }
            val label = materialName(material, i)
            if (metallicRoughness !=
                null
            ) {
                warnings.add("Material '$label': metallic-roughness map '$metallicRoughness' is stored but not used yet")
            }
            if (emissive != null || emissiveFactor != null) warnings.add("Material '$label': emissive data is stored but not used yet")
            val base = color(material, Assimp.AI_MATKEY_COLOR_DIFFUSE) ?: Vector3f(DEFAULT_COLOR_CHANNEL)
            result.add(LoadedMaterial(if (linearColors) toSrgb(base) else base, diffuse, maps))
        }
        return result
    }

    /** glTF color factors are linear while the engine's tint is sRGB (the shaders linearize it). */
    private fun toSrgb(color: Vector3f): Vector3f {
        fun encode(c: Float): Float =
            if (c <=
                SRGB_LINEAR_CUTOFF
            ) {
                c * SRGB_LINEAR_SLOPE
            } else {
                SRGB_SCALE * Math.pow(c.toDouble(), 1.0 / SRGB_GAMMA).toFloat() - SRGB_OFFSET
            }
        return Vector3f(encode(color.x), encode(color.y), encode(color.z))
    }

    private fun materialName(
        material: AIMaterial,
        index: Int,
    ): String {
        val name = AIString.create()
        return if (Assimp.aiGetMaterialString(material, Assimp.AI_MATKEY_NAME, 0, 0, name) ==
            Assimp.aiReturn_SUCCESS
        ) {
            name.dataString()
        } else {
            "#$index"
        }
    }

    private fun color(
        material: AIMaterial,
        key: String,
    ): Vector3f? {
        val wrapper = AIColor4D.create()
        return if (Assimp.aiGetMaterialColor(material, key, Assimp.aiTextureType_NONE, DIFFUSE_TEXTURE_INDEX, wrapper) ==
            Assimp.aiReturn_SUCCESS
        ) {
            Vector3f(wrapper.r(), wrapper.g(), wrapper.b())
        } else {
            null
        }
    }

    /** Reads glTF `alphaMode`, `alphaCutoff` and the alpha of the base colour factor, which only blend and mask use. */
    private fun gltfAlpha(material: AIMaterial): MaterialAlpha {
        val name = AIString.calloc()
        val mode =
            try {
                val found = Assimp.aiGetMaterialString(material, GLTF_ALPHA_MODE, 0, 0, name) == Assimp.aiReturn_SUCCESS
                AlphaMode.entries.firstOrNull { found && it.name == name.dataString() } ?: AlphaMode.OPAQUE
            } finally {
                name.free()
            }
        if (mode == AlphaMode.OPAQUE) return MaterialAlpha()
        val cutoff = float(material, GLTF_ALPHA_CUTOFF) ?: MaterialAlpha.DEFAULT_CUTOFF
        val color = AIColor4D.create()
        val opacity =
            if (Assimp.aiGetMaterialColor(material, Assimp.AI_MATKEY_COLOR_DIFFUSE, Assimp.aiTextureType_NONE, 0, color) ==
                Assimp.aiReturn_SUCCESS
            ) {
                color.a()
            } else {
                1f
            }
        return MaterialAlpha(mode, cutoff.coerceIn(0f, 1f), opacity.coerceIn(0f, 1f))
    }

    private fun float(
        material: AIMaterial,
        key: String,
    ): Float? =
        MemoryStack.stackPush().use { stack ->
            val value = stack.mallocFloat(1)
            val count = stack.ints(1)
            val result = Assimp.aiGetMaterialFloatArray(material, key, Assimp.aiTextureType_NONE, 0, value, count)
            if (result == Assimp.aiReturn_SUCCESS) value[0] else null
        }

    /** Reads a material texture path, extracting embedded images next to the model so they can be cataloged. */
    private fun texture(
        scene: AIScene,
        material: AIMaterial,
        type: Int,
        modelFile: Path,
    ): String? {
        val path = AIString.create()
        val result =
            Assimp.aiGetMaterialTexture(
                material,
                type,
                DIFFUSE_TEXTURE_INDEX,
                path,
                null as java.nio.IntBuffer?,
                null,
                null,
                null,
                null,
                null,
            )
        if (result != Assimp.aiReturn_SUCCESS) return null
        val value = path.dataString()
        return if (value.startsWith(EMBEDDED_TEXTURE_PREFIX)) extractEmbedded(scene, value, modelFile) else value
    }

    private fun extractEmbedded(
        scene: AIScene,
        reference: String,
        modelFile: Path,
    ): String {
        val index = reference.removePrefix(EMBEDDED_TEXTURE_PREFIX).toIntOrNull()
        val textures = scene.mTextures()
        require(index != null && textures != null && index in 0 until scene.mNumTextures()) { "Embedded texture '$reference' is missing" }
        val texture = AITexture.create(textures.get(index))
        require(texture.mHeight() == 0) { "Embedded texture '$reference' is uncompressed and unsupported" }
        val bytes = ByteArray(texture.mWidth())
        texture.pcDataCompressed().get(bytes)
        val extension = texture.achFormatHintString().ifBlank { DEFAULT_EMBEDDED_EXTENSION }
        val directory = modelFile.resolveSibling(modelFile.fileName.toString().substringBeforeLast('.') + EMBEDDED_DIRECTORY_SUFFIX)
        val target = directory.resolve("embedded_$index.$extension")
        if (!Files.exists(target) || !Files.readAllBytes(target).contentEquals(bytes)) {
            Files.createDirectories(directory)
            Files.write(target, bytes)
        }
        return modelFile.parent.relativize(target).joinToString("/")
    }

    private fun processMesh(
        aiMesh: AIMesh,
        meshColor: Vector3f,
    ): MeshData {
        val vertices = ArrayList<Float>()
        val textures = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()

        val bufferPos = aiMesh.mVertices()
        val bufferNorm = aiMesh.mNormals()
        val bufferTex = aiMesh.mTextureCoords(PRIMARY_UV_CHANNEL)

        while (bufferPos.remaining() > 0) {
            val pos = bufferPos.get()
            vertices.add(pos.x())
            vertices.add(pos.y())
            vertices.add(pos.z())

            val norm = bufferNorm!!.get()
            normals.add(norm.x())
            normals.add(norm.y())
            normals.add(norm.z())

            if (bufferTex != null) {
                val tex = bufferTex.get()
                textures.add(tex.x())
                textures.add(tex.y())
            } else {
                textures.add(0.0f)
                textures.add(0.0f)
            }
        }

        val bufferFaces = aiMesh.mFaces()
        while (bufferFaces.remaining() > 0) {
            val face = bufferFaces.get()
            val bufferIndices = face.mIndices()
            while (bufferIndices.remaining() > 0) {
                indices.add(bufferIndices.get())
            }
        }

        return MeshData(
            vertices.toFloatArray(),
            textures.toFloatArray(),
            normals.toFloatArray(),
            indices.toIntArray(),
            meshColor,
        )
    }
}
