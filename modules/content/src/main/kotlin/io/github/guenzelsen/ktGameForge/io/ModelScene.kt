package io.github.guenzelsen.ktGameForge.io

import io.github.guenzelsen.ktGameForge.animation.AnimationClip
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData

/**
 * A model with its node hierarchy.
 *
 * [meshes] holds one entry per node/mesh instance, so a mesh shared by two nodes appears twice. For node-based formats
 * each mesh is named after its node path (suffixed `:k` when a node draws several meshes); that name is the stable
 * reference used by scenes. [clips] holds node animations; their track targets are node paths relative to the root node. [warnings] lists imported data that the renderer does not use yet.
 */
data class ModelScene(
    val nodes: List<ModelNode>,
    val meshes: List<MeshData>,
    val warnings: List<String> = emptyList(),
    val hierarchical: Boolean = false,
    val clips: List<AnimationClip> = emptyList(),
)
