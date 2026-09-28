package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.*
import java.util.UUID

/** Scene snapshots contain asset references, never GPU ownership. */
class EditorSession(val scene: Scene, private val restore: (SceneFile) -> Unit) {
    enum class Mode { EDIT, PLAY, PAUSED }
    var mode = Mode.EDIT
        private set
    var selectedId: UUID? = null
    val selected: GameObject? get() = objects().firstOrNull { it.id == selectedId }
    private val undo = ArrayDeque<SceneFile>()
    private val redo = ArrayDeque<SceneFile>()
    private var baseline = ScenePersistence.capture(scene)
    private var saved = baseline
    private var playSnapshot: SceneFile? = null
    var stepRequested = false
        private set
    val dirty: Boolean get() = (playSnapshot ?: ScenePersistence.capture(scene)) != saved

    fun objects(): List<GameObject> = buildList {
        fun visit(obj: GameObject) { add(obj); obj.children.forEach(::visit) }
        scene.gameObjects.forEach(::visit)
    }

    /** Pick imported models as a unit; individual meshes remain editable in the hierarchy. */
    fun selectFromViewport(hit: GameObject?) {
        val parent = hit?.let { mesh -> objects().firstOrNull { mesh in it.children } }
        val model = hit?.geometryRef?.takeIf { it.type == "model" }
        val modelRoot = parent?.takeIf { root ->
            model != null && root.mesh == null && root.geometryRef == null &&
                root.children.all { it.geometryRef?.type == "model" && it.geometryRef?.path == model.path }
        }
        selectedId = (modelRoot ?: hit)?.id
    }

    /** Called after a completed gesture, so a drag is one undo operation. */
    fun commit() {
        if (mode != Mode.EDIT) return
        val current = ScenePersistence.capture(scene)
        if (current != baseline) {
            undo.addLast(baseline)
            if (undo.size > 100) undo.removeFirst()
            redo.clear()
            baseline = current
        }
    }

    fun edit(action: () -> Unit) { if (mode == Mode.EDIT) { commit(); action(); commit() } }
    fun undo() {
        if (mode != Mode.EDIT) return
        commit()
        if (undo.isNotEmpty()) { redo.addLast(baseline); restore(undo.removeLast()); baseline = ScenePersistence.capture(scene) }
    }
    fun redo() {
        if (mode != Mode.EDIT || redo.isEmpty()) return
        undo.addLast(baseline); restore(redo.removeLast()); baseline = ScenePersistence.capture(scene)
    }
    fun reset() { undo.clear(); redo.clear(); selectedId = null; baseline = ScenePersistence.capture(scene); saved = baseline }
    fun markSaved() { commit(); saved = ScenePersistence.capture(scene) }
    fun create(obj: GameObject) = edit { scene.add(obj); selectedId = obj.id }
    fun delete() = edit { selected?.let { remove(it); selectedId = null } }
    private fun remove(obj: GameObject) {
        scene.gameObjects.remove(obj)
        objects().forEach { it.children.remove(obj) }
        obj.transform.parent = null
    }
    fun reparent(parent: GameObject?) = edit {
        val obj = selected ?: return@edit
        require(parent == null || objects().contains(parent)) { "Parent is not in this scene" }
        var ancestor = parent?.transform
        while (ancestor != null) {
            require(ancestor !== obj.transform) { "An object cannot be parented to itself or its descendants" }
            ancestor = ancestor.parent
        }
        remove(obj)
        if (parent == null) scene.add(obj) else parent.addChild(obj)
    }
    fun duplicate() = edit {
        fun copy(source: GameObject): GameObject = GameObject(source.mesh, source.texture, source.name).also {
            it.setComponents(source.components.map { component -> component.config }); it.geometryRef = source.geometryRef; it.textureRef = source.textureRef
            it.transform.position.set(source.transform.position); it.transform.rotation.set(source.transform.rotation)
            it.transform.scale.set(source.transform.scale); it.useGravity = source.useGravity
            source.children.forEach { child -> it.addChild(copy(child)) }
        }
        selected?.let { source ->
            val clone = copy(source)
            val ids = mutableMapOf<String, String>()
            fun pair(a: GameObject, b: GameObject) { ids[a.id.toString()] = b.id.toString(); a.children.zip(b.children).forEach { pair(it.first, it.second) } }
            fun remap(obj: GameObject) { obj.components.forEach { it.config = it.config.copy(target = ids[it.config.target] ?: it.config.target) }; obj.children.forEach(::remap) }
            pair(source, clone); remap(clone)
            clone.name += " Copy"
            val parent = objects().firstOrNull { source in it.children }
            if (parent == null) scene.add(clone) else parent.addChild(clone)
            selectedId = clone.id
        }
    }
    fun play() {
        if (mode == Mode.EDIT) { commit(); playSnapshot = baseline; restore(baseline) }
        mode = Mode.PLAY
    }
    fun pause() { if (mode == Mode.PLAY) mode = Mode.PAUSED }
    fun step() { if (mode == Mode.PAUSED) stepRequested = true }
    fun consumeStep(): Boolean = stepRequested.also { stepRequested = false }
    fun stop() {
        playSnapshot?.let(restore)
        playSnapshot = null; stepRequested = false; mode = Mode.EDIT
    }
}
