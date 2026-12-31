package io.github.guenzelsen.ktGameForge.graphics.resource

import org.joml.Vector3f

/** Uploaded geometry with the bounds and material metadata needed by the scene. */
interface MeshResource : AutoCloseable {
    val min: Vector3f
    val max: Vector3f
    val color: Vector3f
    val importedTexture: String?

    /** Model-relative path of the imported normal map, or null. */
    val importedNormalTexture: String? get() = null

    /** Transparency of the imported material; opaque for geometry without one. */
    val importedAlpha: MaterialAlpha get() = MaterialAlpha()
}
