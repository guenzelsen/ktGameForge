package com.kotlin.game.engine.core.port

import org.joml.Vector3f

/** Uploaded geometry with the bounds and material metadata needed by the scene. */
interface MeshResource : AutoCloseable {
    val min: Vector3f
    val max: Vector3f
    val color: Vector3f
    val importedTexture: String?
}
