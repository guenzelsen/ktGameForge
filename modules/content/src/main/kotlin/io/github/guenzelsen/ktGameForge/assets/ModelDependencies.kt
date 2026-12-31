package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.io.GltfJson
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** Inspects local model dependencies (OBJ/MTL/textures, glTF buffers/images) before any project files are copied. */
object ModelDependencies {
    private const val DATA_URI_PREFIX = "data:"
    private val GLTF_EXTENSIONS = setOf("gltf", "glb")

    /** Returns true when [path] names a glTF or GLB model. */
    fun isGltf(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in GLTF_EXTENSIONS

    /**
     * Returns the model file and every local file it needs, reporting missing dependencies.
     * Embedded glTF data URIs and GLB chunks need no extra files.
     */
    fun collect(source: Path): List<Path> {
        val model = source.toAbsolutePath().normalize()
        require(Files.isRegularFile(model)) { "Missing model '$model'" }
        val files = linkedSetOf(model)

        fun dependency(
            name: String,
            owner: Path,
        ): Path {
            val normalized = name.trim().replace('\\', '/')
            require(
                normalized.isNotBlank() && !normalized.startsWith('/') && !normalized.contains(':'),
            ) { "Invalid dependency '$name' in $owner" }
            val path = owner.parent.resolve(normalized).normalize()
            require(Files.isRegularFile(path)) { "Missing dependency '$name' referenced by $owner" }
            return path
        }
        if (isGltf(model.fileName.toString())) {
            gltfUris(model).forEach { uri -> files.add(dependency(decode(uri), model)) }
            return files.toList()
        }
        Files.readAllLines(model).forEach { line ->
            if (line.trimStart().startsWith("mtllib ")) {
                val mtl = dependency(line.trim().substringAfter(' '), model)
                files.add(mtl)
                Files.readAllLines(mtl).forEach { materialLine ->
                    if (materialLine.trimStart().startsWith("map_Kd ")) {
                        val texture = materialLine.trim().substringAfter(' ').trim()
                        require(!texture.startsWith('-')) { "Unsupported diffuse texture options in $mtl: $texture" }
                        files.add(dependency(texture, mtl))
                    }
                }
            }
        }
        return files.toList()
    }

    private fun decode(uri: String): String = URLDecoder.decode(uri.replace("+", "%2B"), StandardCharsets.UTF_8)

    private fun gltfUris(model: Path): List<String> {
        val root = GltfJson.read(model)
        return listOf("buffers", "images")
            .flatMap { key ->
                root.getAsJsonArray(key)?.mapNotNull { entry -> entry.asJsonObject.get("uri")?.asString } ?: emptyList()
            }.filterNot { it.startsWith(DATA_URI_PREFIX) }
    }
}
