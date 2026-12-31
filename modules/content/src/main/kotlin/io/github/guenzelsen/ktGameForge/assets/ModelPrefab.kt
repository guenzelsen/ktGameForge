package io.github.guenzelsen.ktGameForge.assets

import io.github.guenzelsen.ktGameForge.animation.ClipNames
import io.github.guenzelsen.ktGameForge.animation.LoopMode
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.io.ModelNode
import io.github.guenzelsen.ktGameForge.io.ModelScene
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import java.util.UUID

/** Builds the prefab source document that mirrors an imported node hierarchy. */
object ModelPrefab {
    private const val HALF = 0.5f
    private const val MINIMUM_EXTENT = 0.01f

    /**
     * Returns a single-root prefab for [scene]. Object IDs derive from [assetId] and the node path, so regenerating
     * after a reimport keeps source IDs stable for linked instances. [textureRef] maps a model-relative texture path to a catalog reference.
     */
    fun build(
        assetId: String,
        scene: ModelScene,
        options: ModelImportOptions,
        textureRef: (String) -> String?,
    ): SceneFile {
        require(scene.hierarchical && scene.nodes.isNotEmpty()) { "Model has no node hierarchy" }
        val reference = "asset:$assetId"
        val byParent = scene.nodes.groupBy { it.parentPath }

        fun id(key: String) = UUID.nameUUIDFromBytes("$assetId:$key".toByteArray()).toString()

        fun meshObject(
            index: Int,
            name: String,
            nodePath: String,
        ): ObjectFile {
            val mesh = scene.meshes[index]
            val texture = mesh.importedTexture?.let(textureRef)
            val normal = mesh.material?.normalTexture?.let(textureRef)
            val alpha = mesh.material?.alpha ?: MaterialAlpha()
            val components =
                buildList {
                    add(
                        ComponentFile(
                            type = ComponentTypes.MESH_RENDERER,
                            texture = texture,
                            normalTexture = normal,
                            color = listOf(mesh.color.x, mesh.color.y, mesh.color.z),
                            alphaMode = alpha.mode,
                            alphaCutoff = alpha.cutoff,
                            opacity = alpha.opacity,
                        ),
                    )
                    if (options.generateColliders && nodePath !in options.skipColliders) add(collider(mesh))
                }
            return ObjectFile(
                id = id(mesh.name),
                name = name,
                geometry = GeometryFile(GeometryTypes.MODEL, reference, index, meshName = mesh.name),
                texture = texture,
                components = components,
            )
        }

        fun objectFor(node: ModelNode): ObjectFile {
            val children = byParent[node.path].orEmpty().map(::objectFor)
            val own = node.meshIndices
            return if (own.size == 1) {
                meshObject(own.single(), node.name, node.path).copy(
                    id = id(node.path),
                    position = node.position.toList(),
                    rotation = node.rotation.toList(),
                    scale = node.scale.toList(),
                    children = children,
                )
            } else {
                ObjectFile(
                    id = id(node.path),
                    name = node.name,
                    position = node.position.toList(),
                    rotation = node.rotation.toList(),
                    scale = node.scale.toList(),
                    children = own.mapIndexed { k, index -> meshObject(index, "${node.name} mesh $k", node.path) } + children,
                )
            }
        }
        val root = objectFor(byParent.getValue(null).single())
        val animated =
            if (options.importAnimations &&
                scene.clips.isNotEmpty()
            ) {
                root.copy(components = root.components + animator(scene))
            } else {
                root
            }
        return SceneFile(objects = listOf(animated))
    }

    /** Clips named for a behavior (door "open", platform "move") wait for that behavior; the rest play on load. */
    private fun animator(scene: ModelScene) =
        ComponentFile(
            loopMode = behaviorLoopMode(scene),
            type = ComponentTypes.ANIMATOR,
            clips = scene.clips,
            clip = scene.clips.first().name,
            autoPlay = scene.clips.none { it.name in ClipNames.BEHAVIOR_DRIVEN },
        )

    /** Doors stop at either end of their clip, platforms bounce; other clips keep the default looping. */
    private fun behaviorLoopMode(scene: ModelScene): LoopMode {
        val names = scene.clips.map { it.name }
        return when {
            ClipNames.OPEN in names -> LoopMode.ONCE
            ClipNames.MOVE in names -> LoopMode.PING_PONG
            else -> ComponentFile(type = ComponentTypes.ANIMATOR).loopMode
        }
    }

    private fun collider(mesh: MeshData): ComponentFile {
        val min = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        val max = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (i in mesh.positions.indices) {
            val axis = i % 3
            min[axis] = minOf(min[axis], mesh.positions[i])
            max[axis] = maxOf(max[axis], mesh.positions[i])
        }
        return ComponentFile(
            type = ComponentTypes.COLLIDER,
            center = List(3) { (min[it] + max[it]) * HALF },
            halfExtents = List(3) { ((max[it] - min[it]) * HALF).coerceAtLeast(MINIMUM_EXTENT) },
        )
    }

    private fun org.joml.Vector3f.toList() = listOf(x, y, z)
}
