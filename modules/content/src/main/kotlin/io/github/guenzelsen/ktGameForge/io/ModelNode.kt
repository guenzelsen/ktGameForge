package io.github.guenzelsen.ktGameForge.io

import org.joml.Vector3f

/**
 * One node of an imported model hierarchy.
 *
 * @property path stable identifier: node names joined by `/` from the root, with `#n` added to repeated sibling names.
 * @property rotation Euler XYZ angles in degrees, matching the engine's transform convention.
 * @property meshIndices indices into [ModelScene.meshes] drawn by this node.
 */
data class ModelNode(
    val path: String,
    val name: String,
    val parentPath: String?,
    val position: Vector3f,
    val rotation: Vector3f,
    val scale: Vector3f,
    val meshIndices: List<Int>,
)
