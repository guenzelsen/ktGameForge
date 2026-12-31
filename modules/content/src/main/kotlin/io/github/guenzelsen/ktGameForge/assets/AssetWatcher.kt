package io.github.guenzelsen.ktGameForge.assets

import java.nio.file.Files
import java.nio.file.Path

/**
 * Detects edits to the files behind project model and texture assets by comparing modification time and size.
 *
 * Call [poll] periodically from one thread. A change is reported only after the files stay unchanged for one further
 * poll, so half-written exports are not imported. The caller reimports the returned assets on the graphics thread.
 */
class AssetWatcher {
    private data class Stamp(
        val modified: Long,
        val size: Long,
    )

    private var root: Path? = null
    private val known = HashMap<String, Map<Path, Stamp>>()
    private val pending = HashMap<String, Map<Path, Stamp>>()

    /** Dependency lists, re-read only when the model file itself changes. */
    private val dependencies = HashMap<String, Pair<Stamp, List<Path>>>()

    /** Forgets recorded state, so the next [poll] only establishes a baseline. */
    fun reset() {
        root = null
        known.clear()
        pending.clear()
        dependencies.clear()
    }

    /** Returns assets whose files changed since the last stable poll, textures before models. */
    fun poll(project: Project): List<ProjectAsset> {
        if (root != project.root) {
            reset()
            root = project.root
        }
        val live = project.assets.filter { it.type == ProjectFiles.MODEL || it.type == ProjectFiles.TEXTURE }
        known.keys.retainAll(live.map { it.id }.toSet())
        pending.keys.retainAll(live.map { it.id }.toSet())
        val changed = ArrayList<ProjectAsset>()
        for (asset in live) {
            val current = stamps(project, asset)
            val previous = known[asset.id]
            when {
                previous == null -> known[asset.id] = current
                current == previous -> pending.remove(asset.id)
                pending[asset.id] == current -> {
                    known[asset.id] = current
                    pending.remove(asset.id)
                    changed.add(asset)
                }
                else -> pending[asset.id] = current
            }
        }
        return changed.sortedBy { if (it.type == ProjectFiles.TEXTURE) 0 else 1 }
    }

    private fun stamps(
        project: Project,
        asset: ProjectAsset,
    ): Map<Path, Stamp> {
        val main = project.resolve(asset.path)
        val files =
            if (asset.type == ProjectFiles.MODEL) {
                val stamp = stamp(main)
                if (dependencies[asset.id]?.first == stamp) {
                    dependencies.getValue(asset.id).second
                } else {
                    val collected =
                        try {
                            ModelDependencies.collect(main)
                        } catch (error: RuntimeException) {
                            dependencies[asset.id]?.second
                                ?: listOf(main)
                        }
                    collected.also { dependencies[asset.id] = stamp to it }
                }
            } else {
                listOf(main)
            }
        return files.associateWith(::stamp)
    }

    private fun stamp(file: Path): Stamp =
        try {
            Stamp(Files.getLastModifiedTime(file).toMillis(), Files.size(file))
        } catch (error: java.io.IOException) {
            Stamp(-1, -1)
        }
}
