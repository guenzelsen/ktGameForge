package com.kotlin.game.engine.scene

import java.util.UUID

/** Prefabs use a single-root scene document; instances are independent editable copies. */
object Prefabs {
    /** Copies a prefab with fresh object identifiers. */
    fun instantiate(file: SceneFile): ObjectFile {
        SceneFiles.validate(file)
        require(file.objects.size == 1) { "A prefab must contain one root" }
        val ids = mutableMapOf<String, String>()
        fun collect(obj: ObjectFile) { ids[obj.id] = UUID.randomUUID().toString(); obj.children.forEach(::collect) }
        collect(file.objects.single())
        fun clone(obj: ObjectFile): ObjectFile = obj.copy(id = ids.getValue(obj.id),
            components = obj.components?.map { it.copy(target = ids[it.target] ?: it.target) }, children = obj.children.map(::clone))
        return clone(file.objects.single())
    }
}
