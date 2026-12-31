package io.github.guenzelsen.ktGameForge.graphics.resource

import org.joml.Vector3f

/** CPU geometry and material data passed to a graphics backend for upload. */
data class MeshData(
    val positions: FloatArray,
    val texCoords: FloatArray,
    val normals: FloatArray,
    val indices: IntArray,
    val color: Vector3f = Vector3f(1f),
    val importedTexture: String? = null,
    val name: String = "",
    val material: MaterialData? = null,
)
