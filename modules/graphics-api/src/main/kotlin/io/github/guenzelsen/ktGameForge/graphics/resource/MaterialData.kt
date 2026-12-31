package io.github.guenzelsen.ktGameForge.graphics.resource

import org.joml.Vector3f

/**
 * Imported material maps beyond base color. Texture values are paths relative to the model file.
 * Renderers sample [normalTexture]; the other maps are stored so the importer can report them as unused.
 */
data class MaterialData(
    val normalTexture: String? = null,
    val metallicRoughnessTexture: String? = null,
    val emissiveTexture: String? = null,
    val emissiveFactor: Vector3f? = null,
    val alpha: MaterialAlpha = MaterialAlpha(),
)
