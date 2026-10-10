package com.kotlin.game.engine.scene

/** Traverses object references stored by component settings. */
object ComponentReferences {
    /** Replaces internal target IDs and leaves explicit external references intact. */
    fun remap(file: ComponentFile, ids: Map<String, String>): ComponentFile =
        file.copy(target = ids[file.target] ?: file.target)

    /** Reports targets missing from a scene or prefab. */
    fun missing(file: SceneFile): List<String> {
        val objects = mutableListOf<ObjectFile>()
        fun collect(obj: ObjectFile) { objects += obj; obj.children.forEach(::collect) }
        file.objects.forEach(::collect)
        val ids = objects.map { it.id }.toSet()
        return objects.flatMap { obj -> obj.components.orEmpty().mapNotNull { component ->
            component.target?.takeIf { it !in ids }?.let { "${obj.name} (${obj.id}) has missing target $it" }
        } }
    }
}
