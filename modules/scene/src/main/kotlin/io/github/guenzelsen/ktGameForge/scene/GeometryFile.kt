package io.github.guenzelsen.ktGameForge.scene

/** Serialized reference to built-in or imported geometry. */
data class GeometryFile(
    val type: String,
    val path: String? = null,
    val mesh: Int? = null,
    val size: Float? = null,
    val meshName: String? = null,
)
