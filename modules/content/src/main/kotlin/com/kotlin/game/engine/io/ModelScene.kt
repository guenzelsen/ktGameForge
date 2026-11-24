package com.kotlin.game.engine.io

import com.kotlin.game.engine.graphics.resource.MeshData

/**
 * A model with its node hierarchy.
 *
 * [meshes] holds one entry per node/mesh instance, so a mesh shared by two nodes appears twice. For node-based formats
 * each mesh is named after its node path (suffixed `:k` when a node draws several meshes); that name is the stable
 * reference used by scenes. [warnings] lists imported data that the renderer does not use yet.
 */
data class ModelScene(
    val nodes: List<ModelNode>,
    val meshes: List<MeshData>,
    val warnings: List<String> = emptyList(),
    val hierarchical: Boolean = false,
)
