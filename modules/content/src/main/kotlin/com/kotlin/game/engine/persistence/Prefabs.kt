package com.kotlin.game.engine.persistence

import com.google.gson.Gson
import com.kotlin.game.engine.assets.Project
import com.kotlin.game.engine.document.ComponentProperties
import com.kotlin.game.engine.document.ComponentReferences
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ObjectFile
import com.kotlin.game.engine.scene.PrefabLink
import com.kotlin.game.engine.scene.SceneFile
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** Instantiation and three-way synchronization for single-root prefabs. */
object Prefabs {
    private val gson = Gson()
    private val objectProperties = listOf("name", "position", "rotation", "scale", "geometry", "texture")

    /** Refreshes linked roots from available source documents and reports missing sources. */
    fun refreshAvailable(
        file: SceneFile,
        project: Project?,
        issues: MutableList<String>,
    ): SceneFile {
        fun update(obj: ObjectFile): ObjectFile {
            val link = obj.prefabLink
            if (link == null) return obj.copy(children = obj.children.map(::update))
            return try {
                val path =
                    if (link.asset.startsWith("asset:")) {
                        val owner = requireNotNull(project) { "Project is unavailable" }
                        owner.resolve(owner.asset(link.asset.removePrefix("asset:")).path)
                    } else {
                        Path.of(link.asset)
                    }
                require(Files.isRegularFile(path)) { "Prefab source is missing: $path" }
                val source = SceneFiles.read(path)
                val overlap = conflicts(obj, source)
                if (overlap.isNotEmpty()) issues += "${obj.name}: instance overrides win over changed source at ${overlap.joinToString()}"
                refresh(obj, source)
            } catch (error: Exception) {
                issues += "${obj.name}: ${error.message}"
                obj
            }
        }
        return file.copy(objects = file.objects.map(::update))
    }

    /** Copies a prefab with fresh object identifiers and no source relationship. */
    fun instantiate(file: SceneFile): ObjectFile = instantiate(file, null)

    /** Copies a prefab, linking every node to its stable source ID when [asset] is supplied. */
    fun instantiate(
        file: SceneFile,
        asset: String?,
    ): ObjectFile {
        SceneFiles.validate(file)
        require(file.objects.size == 1) { "A prefab must contain one root" }
        require(
            flatten(file.objects.single()).none {
                it.prefabLink != null || it.prefabSourceId != null
            },
        ) { "Nested or linked prefab sources are not supported" }
        val source = clean(file.objects.single())
        val ids = ids(source)

        fun clone(obj: ObjectFile): ObjectFile =
            obj.copy(
                id = ids.getValue(obj.id),
                components = obj.components?.map { ComponentReferences.remap(it, ids) },
                children = obj.children.map(::clone),
                prefabSourceId = if (asset == null) null else obj.id,
                prefabLink = if (asset != null && obj.id == source.id) PrefabLink(asset, source) else null,
            )
        return clone(source)
    }

    /** Discards instance overrides, keeping stable runtime IDs while loading the latest source. */
    fun revert(
        root: ObjectFile,
        file: SceneFile,
    ): ObjectFile {
        val link = requireNotNull(root.prefabLink)
        val live = index(root)
        val ids = sourceIds(link.base).associateWith { live[it]?.id ?: UUID.randomUUID().toString() }

        fun reset(obj: ObjectFile): ObjectFile =
            obj.copy(
                id = ids.getValue(obj.id),
                prefabSourceId = obj.id,
                prefabLink = if (obj.id == link.base.id) link else null,
                components = obj.components?.map { ComponentReferences.remap(it, ids) },
                children = obj.children.map(::reset),
            )
        return refresh(reset(link.base), file)
    }

    /** Converts one linked instance into a new source revision with source IDs. */
    fun asSource(root: ObjectFile): ObjectFile {
        requireNotNull(root.prefabLink) { "Object is not a linked prefab root" }
        val ids = flatten(root).associate { obj -> obj.id to (obj.prefabSourceId ?: UUID.randomUUID().toString()) }

        fun convert(obj: ObjectFile): ObjectFile =
            obj.copy(
                id = ids[obj.id] ?: UUID.randomUUID().toString(),
                prefabSourceId = null,
                prefabLink = null,
                components = obj.components?.map { ComponentReferences.remap(it, ids) },
                children = obj.children.map(::convert),
            )
        return convert(root)
    }

    /** Makes an independent copy of a linked or unlinked hierarchy. */
    fun unpack(root: ObjectFile): ObjectFile =
        root.copy(
            prefabLink = null,
            prefabSourceId = null,
            children = root.children.map(::unpack),
        )

    /** Lists property paths changed from the last synchronized source. */
    fun overrides(root: ObjectFile): List<String> {
        val base = root.prefabLink?.base ?: return emptyList()
        val instance = index(root)
        val paths = mutableListOf<String>()

        fun visit(source: ObjectFile) {
            val current = instance[source.id]
            if (current == null) {
                paths += "${source.id}/removed"
                return
            }
            val a = gson.toJsonTree(current).asJsonObject
            val b = gson.toJsonTree(source).asJsonObject
            objectProperties.forEach { key -> if (a.get(key) != b.get(key)) paths += "${source.id}/$key" }
            val oldComponents = source.components.orEmpty().associateBy { it.type }
            val liveComponents = current.components.orEmpty().associateBy { it.type }
            (oldComponents.keys + liveComponents.keys).forEach { type ->
                val old = oldComponents[type]
                val live = liveComponents[type]
                if (old == null || live == null) {
                    paths += "${source.id}/components/$type"
                } else {
                    val oldJson = gson.toJsonTree(old).asJsonObject
                    val liveJson = gson.toJsonTree(live).asJsonObject
                    ComponentProperties.keys(type).forEach { key ->
                        val aValue = if (key == "target") sourceTarget(liveJson.get(key), root) else liveJson.get(key)
                        if (aValue != oldJson.get(key)) paths += "${source.id}/components/$type/$key"
                    }
                }
            }
            source.children.forEach(::visit)
        }
        visit(base)
        val sourceIds = sourceIds(base).toSet()
        flatten(root).filter { it.prefabSourceId == null || it.prefabSourceId !in sourceIds }.forEach {
            paths += "${it.id}/added"
        }
        return paths
    }

    /** Reports properties changed on both sides; instance values win on refresh. */
    fun conflicts(
        root: ObjectFile,
        file: SceneFile,
    ): List<String> {
        val base = root.prefabLink?.base ?: return emptyList()
        val next = file.objects.singleOrNull() ?: return emptyList()
        val old = flatten(base).associateBy { it.id }
        val current = index(root)
        val revised = flatten(next).associateBy { it.id }
        val conflicts = mutableListOf<String>()
        old.forEach { (id, before) ->
            val live = current[id] ?: return@forEach
            val after = revised[id] ?: return@forEach
            val a = gson.toJsonTree(before).asJsonObject
            val b = gson.toJsonTree(live).asJsonObject
            val c = gson.toJsonTree(after).asJsonObject
            objectProperties.forEach { key ->
                if (a.get(key) != b.get(key) && a.get(key) != c.get(key) && b.get(key) != c.get(key)) {
                    conflicts += "$id/$key"
                }
            }
            val beforeComponents = before.components.orEmpty().associateBy { it.type }
            val liveComponents = live.components.orEmpty().associateBy { it.type }
            val afterComponents = after.components.orEmpty().associateBy { it.type }
            beforeComponents.forEach { (type, oldComponent) ->
                val liveComponent = liveComponents[type] ?: return@forEach
                val afterComponent = afterComponents[type] ?: return@forEach
                val oldJson = gson.toJsonTree(oldComponent).asJsonObject
                val liveJson = gson.toJsonTree(liveComponent).asJsonObject
                val afterJson = gson.toJsonTree(afterComponent).asJsonObject
                ComponentProperties.keys(type).forEach { key ->
                    val liveValue = if (key == "target") sourceTarget(liveJson.get(key), root) else liveJson.get(key)
                    if (oldJson.get(key) != liveValue && oldJson.get(key) != afterJson.get(key) && liveValue != afterJson.get(key)) {
                        conflicts += "$id/components/$type/$key"
                    }
                }
            }
        }
        return conflicts
    }

    /** Merges a revised source with instance edits and keeps object IDs and internal links. */
    fun refresh(
        root: ObjectFile,
        file: SceneFile,
    ): ObjectFile {
        val link = requireNotNull(root.prefabLink) { "Object is not a linked prefab root" }
        SceneFiles.validate(file)
        require(file.objects.size == 1) { "A prefab must contain one root" }
        require(
            flatten(file.objects.single()).none {
                it.prefabLink != null || it.prefabSourceId != null
            },
        ) { "Nested or linked prefab sources are not supported" }
        require(
            flatten(file.objects.single()).none {
                it.prefabLink != null || it.prefabSourceId != null
            },
        ) { "Nested or linked prefab sources are not supported" }
        val source = clean(file.objects.single())
        require(source.id == link.base.id) { "Prefab root ID changed; source identity is lost" }
        val old = flatten(link.base).associateBy { it.id }
        val live = index(root)
        val ids = sourceIds(source).associateWith { live[it]?.id ?: UUID.randomUUID().toString() }

        fun merge(next: ObjectFile): ObjectFile {
            val before = old[next.id]
            val current = live[next.id]
            val fresh =
                next.copy(
                    id = ids.getValue(next.id),
                    prefabSourceId = next.id,
                    components = next.components?.map { ComponentReferences.remap(it, ids) },
                )
            if (before == null ||
                current == null
            ) {
                return fresh.copy(children = next.children.filterNot { it.id in old && it.id !in live }.map(::merge))
            }
            val baseObject = gson.toJsonTree(before).asJsonObject
            val liveObject = gson.toJsonTree(current).asJsonObject
            val merged = gson.toJsonTree(fresh).asJsonObject
            objectProperties.forEach { key ->
                if (liveObject.get(key) != baseObject.get(key)) {
                    merged.add(key, liveObject.get(key)?.deepCopy())
                }
            }
            val oldComponents = before.components.orEmpty().associateBy { it.type }
            val currentComponents = current.components.orEmpty().associateBy { it.type }
            val nextComponents = fresh.components.orEmpty().associateBy { it.type }
            val output = mutableListOf<ComponentFile>()
            nextComponents.forEach { (type, newComponent) ->
                val oldComponent = oldComponents[type]
                val liveComponent = currentComponents[type]
                if (oldComponent != null && liveComponent == null) return@forEach // explicit removal
                if (oldComponent == null) {
                    output += liveComponent ?: newComponent
                    return@forEach
                }
                if (liveComponent == null) {
                    output += newComponent
                    return@forEach
                }
                val a = gson.toJsonTree(oldComponent).asJsonObject
                val b = gson.toJsonTree(liveComponent).asJsonObject
                val c = gson.toJsonTree(newComponent).asJsonObject
                ComponentProperties.keys(type).forEach { key ->
                    val currentValue = if (key == "target") sourceTarget(b.get(key), root) else b.get(key)
                    if (currentValue != a.get(key)) {
                        c.add(key, b.get(key)?.deepCopy())
                    }
                }
                output += gson.fromJson(c, ComponentFile::class.java)
            }
            currentComponents.filterKeys { it !in oldComponents && it !in nextComponents }.values.forEach(output::add)
            merged.add("components", gson.toJsonTree(output))
            val result = gson.fromJson(merged, ObjectFile::class.java)
            return result.copy(
                children =
                    next.children.filterNot { it.id in old && it.id !in live }.map(::merge) +
                        current.children.filter { it.prefabSourceId == null },
                prefabLink = if (next.id == source.id) PrefabLink(link.asset, source) else null,
            )
        }
        val result = merge(source)
        return result
    }

    private fun clean(obj: ObjectFile): ObjectFile =
        obj.copy(
            prefabSourceId = null,
            prefabLink = null,
            children = obj.children.map(::clean),
        )

    private fun ids(root: ObjectFile): Map<String, String> = sourceIds(root).associateWith { UUID.randomUUID().toString() }

    private fun sourceIds(root: ObjectFile): List<String> = flatten(root).map { it.id }

    private fun flatten(root: ObjectFile): List<ObjectFile> = listOf(root) + root.children.flatMap(::flatten)

    private fun index(root: ObjectFile): Map<String, ObjectFile> =
        flatten(root)
            .mapNotNull {
                it.prefabSourceId?.let { id -> id to it }
            }.toMap()

    private fun sourceTarget(
        value: com.google.gson.JsonElement?,
        root: ObjectFile,
    ): com.google.gson.JsonElement? {
        if (value == null || value.isJsonNull) return value
        val target = flatten(root).firstOrNull { it.id == value.asString }?.prefabSourceId ?: return value
        return gson.toJsonTree(target)
    }
}
