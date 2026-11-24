package com.kotlin.game.engine.assets

import com.kotlin.game.engine.graphics.resource.MeshData
import com.kotlin.game.engine.io.ModelNode
import com.kotlin.game.engine.io.ModelScene
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GeometryFile
import com.kotlin.game.engine.scene.GeometryTypes
import com.kotlin.game.engine.scene.ObjectFile
import com.kotlin.game.engine.scene.SceneFile
import java.util.UUID

/** Builds the prefab source document that mirrors an imported node hierarchy. */
object ModelPrefab {
    private const val HALF = 0.5f
    private const val MINIMUM_EXTENT = 0.01f

    /**
     * Returns a single-root prefab for [scene]. Object IDs derive from [assetId] and the node path, so regenerating
     * after a reimport keeps source IDs stable for linked instances. [textureRef] maps a model-relative texture path to a catalog reference.
     */
    fun build(assetId: String, scene: ModelScene, options: ModelImportOptions, textureRef: (String) -> String?): SceneFile {
        require(scene.hierarchical && scene.nodes.isNotEmpty()) { "Model has no node hierarchy" }
        val reference = "asset:$assetId"
        val byParent = scene.nodes.groupBy { it.parentPath }
        fun id(key: String) = UUID.nameUUIDFromBytes("$assetId:$key".toByteArray()).toString()
        fun meshObject(index: Int, name: String, nodePath: String): ObjectFile {
            val mesh = scene.meshes[index]
            val texture = mesh.importedTexture?.let(textureRef)
            val components = buildList {
                add(ComponentFile(type = ComponentTypes.MESH_RENDERER, texture = texture, color = listOf(mesh.color.x, mesh.color.y, mesh.color.z)))
                if (options.generateColliders && nodePath !in options.skipColliders) add(collider(mesh))
            }
            return ObjectFile(id = id(mesh.name), name = name, geometry = GeometryFile(GeometryTypes.MODEL, reference, index, meshName = mesh.name),
                texture = texture, components = components)
        }
        fun objectFor(node: ModelNode): ObjectFile {
            val children = byParent[node.path].orEmpty().map(::objectFor)
            val own = node.meshIndices
            return if (own.size == 1) meshObject(own.single(), node.name, node.path).copy(
                id = id(node.path), position = node.position.toList(), rotation = node.rotation.toList(), scale = node.scale.toList(), children = children)
            else ObjectFile(id = id(node.path), name = node.name, position = node.position.toList(), rotation = node.rotation.toList(), scale = node.scale.toList(),
                children = own.mapIndexed { k, index -> meshObject(index, "${node.name} mesh $k", node.path) } + children)
        }
        return SceneFile(objects = listOf(objectFor(byParent.getValue(null).single())))
    }

    private fun collider(mesh: MeshData): ComponentFile {
        val min = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        val max = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (i in mesh.positions.indices) {
            val axis = i % 3
            min[axis] = minOf(min[axis], mesh.positions[i]); max[axis] = maxOf(max[axis], mesh.positions[i])
        }
        return ComponentFile(type = ComponentTypes.COLLIDER,
            center = List(3) { (min[it] + max[it]) * HALF },
            halfExtents = List(3) { ((max[it] - min[it]) * HALF).coerceAtLeast(MINIMUM_EXTENT) })
    }

    private fun org.joml.Vector3f.toList() = listOf(x, y, z)
}
