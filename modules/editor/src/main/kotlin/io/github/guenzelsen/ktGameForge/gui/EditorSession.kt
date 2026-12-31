package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.document.ComponentReferences
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.kernel.RunState
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.uuid.Uuid

/** Scene snapshots contain asset references, never GPU ownership. */
class EditorSession(
    val scene: Scene,
    private val restore: (SceneFile) -> Unit,
) {
    /** Run mode and step requests; the application loop reads the same instance. */
    val runState = RunState()
    val mode: RunMode get() = runState.mode
    var selectedId: Uuid? = null
        set(value) {
            field = value
            selectedIds.clear()
            if (value != null) selectedIds.add(value)
        }
    val selectedIds = linkedSetOf<Uuid>()
    val selected: GameObject? get() = objects().firstOrNull { it.id == selectedId }
    val selection: List<GameObject> get() = objects().filter { it.id in selectedIds }

    private data class HistoryEntry(
        val file: SceneFile,
        val externalUndo: (() -> Unit)? = null,
        val externalRedo: (() -> Unit)? = null,
    )

    private val undo = ArrayDeque<HistoryEntry>()
    private val redo = ArrayDeque<HistoryEntry>()

    /**
     * Puts temporary preview poses (timeline scrubbing) back to the authored values. Called before every snapshot so
     * history, saves and Play never capture a previewed pose.
     */
    var restorePreview: () -> Unit = {}

    /** Captures the editable scene after dropping any timeline preview. */
    fun snapshot(): SceneFile {
        restorePreview()
        return ScenePersistence.capture(scene)
    }

    private var baseline = snapshot()
    private var saved = baseline
    private var playSnapshot: SceneFile? = null
    var revision = 0L
        private set
    val stepRequested: Boolean get() = runState.stepRequested
    val dirty: Boolean get() = (playSnapshot ?: baseline) != saved
    val historyBytes: Int get() = (undo.sumOf { SceneFiles.encode(it.file).length } + redo.sumOf { SceneFiles.encode(it.file).length }) * 2

    /** Returns all scene objects, including descendants. */
    fun objects(): List<GameObject> = scene.objects()

    /** Toggles membership while keeping the last selected object active. */
    fun toggle(obj: GameObject) {
        val ids = selectedIds.toMutableSet()
        if (!ids.add(obj.id)) ids.remove(obj.id)
        selectedId = ids.lastOrNull()
        selectedIds.clear()
        selectedIds.addAll(ids)
    }

    /** Picks imported models as a unit. */
    fun selectFromViewport(
        hit: GameObject?,
        toggle: Boolean = false,
    ) {
        val parent = hit?.let { mesh -> objects().firstOrNull { mesh in it.children } }
        val model = hit?.geometryRef?.takeIf { it.type == GeometryTypes.MODEL }
        val modelRoot =
            parent?.takeIf { root ->
                model != null &&
                    root.mesh == null &&
                    root.geometryRef == null &&
                    root.children.all { it.geometryRef?.type == GeometryTypes.MODEL && it.geometryRef?.path == model.path }
            }
        val target = modelRoot ?: hit
        if (toggle && target != null) toggle(target) else selectedId = target?.id
    }

    /** Commits one completed gesture to history. */
    fun commit() {
        if (mode != RunMode.EDIT) return
        val current = snapshot()
        if (current != baseline) {
            undo.addLast(HistoryEntry(baseline))
            if (undo.size > HISTORY_LIMIT) undo.removeFirst()
            redo.clear()
            baseline = current
            revision++
        }
    }

    /** Applies an editor change and records one undo state. */
    fun edit(action: () -> Unit) {
        if (mode == RunMode.EDIT) {
            commit()
            action()
            commit()
        }
    }

    /** Restores the previous editor state. */
    fun undo() {
        if (mode != RunMode.EDIT) return
        commit()
        if (undo.isNotEmpty()) {
            val entry = undo.last()
            entry.externalUndo?.invoke()
            redo.addLast(HistoryEntry(baseline, entry.externalUndo, entry.externalRedo))
            undo.removeLast()
            restore(entry.file)
            baseline = snapshot()
            revision++
        }
    }

    /** Restores the next editor state. */
    fun redo() {
        if (mode != RunMode.EDIT || redo.isEmpty()) return
        val entry = redo.last()
        entry.externalRedo?.invoke()
        undo.addLast(HistoryEntry(baseline, entry.externalUndo, entry.externalRedo))
        redo.removeLast()
        restore(entry.file)
        baseline = snapshot()
        revision++
    }

    /** Couples the most recent scene edit to an external prefab document change. */
    fun attachExternalEdit(
        revert: () -> Unit,
        apply: () -> Unit,
    ) {
        require(undo.isNotEmpty()) { "No edit to attach" }
        val entry = undo.removeLast()
        undo.addLast(entry.copy(externalUndo = revert, externalRedo = apply))
    }

    /** Clears accumulated state. */
    fun reset() {
        undo.clear()
        redo.clear()
        selectedId = null
        baseline = snapshot()
        saved = baseline
        revision++
    }

    /** Applies an explicit recovery snapshot without changing the last saved revision. */
    fun recover(file: SceneFile) {
        if (mode == RunMode.EDIT) {
            restore(file)
            commit()
        }
    }

    /** Marks the current scene state as saved. */
    fun markSaved() {
        commit()
        saved = baseline
    }

    /** Adds an object through the editor history. */
    fun create(obj: GameObject) =
        edit {
            scene.add(obj)
            selectedId = obj.id
        }

    /** Applies a document-level prefab edit as one undoable scene replacement. */
    fun replaceObjects(change: (ObjectFile) -> ObjectFile) =
        edit {
            val file = snapshot()
            val selected = selectedId

            fun update(obj: ObjectFile): ObjectFile =
                change(obj).let { changed ->
                    if (changed === obj) obj.copy(children = obj.children.map(::update)) else changed
                }
            restore(file.copy(objects = file.objects.map(::update)))
            selectedId = selected?.takeIf { scene.find(it.toString()) != null }
        }

    /** Selected objects without selected ancestors, suitable for group transforms. */
    fun rootsOfSelection(): List<GameObject> {
        val ids = selectedIds.toSet()
        return selection.filter { obj ->
            var ancestor = obj.transform.parent
            while (ancestor != null) {
                if (objects().any { it.id in ids && it.transform === ancestor }) return@filter false
                ancestor = ancestor.parent
            }
            true
        }
    }

    /** Deletes all selected roots and their descendants in one undo entry. */
    fun delete() =
        edit {
            rootsOfSelection().forEach(::remove)
            selectedId = null
        }

    private fun remove(obj: GameObject) {
        scene.gameObjects.remove(obj)
        objects().forEach { it.children.remove(obj) }
        obj.transform.parent = null
    }

    /** Reparents the active object. Preserve-world rejects matrices requiring shear or singular scale. */
    fun reparent(
        parent: GameObject?,
        preserveWorld: Boolean = false,
    ) = edit {
        val obj = selected ?: return@edit
        require(obj.prefabSourceId == null || obj.prefabLink != null) { "Unpack the prefab before reparenting a linked child" }
        require(parent == null || objects().contains(parent)) { "Parent is not in this scene" }
        var ancestor = parent?.transform
        while (ancestor != null) {
            require(ancestor !== obj.transform) { "An object cannot be parented to itself or its descendants" }
            ancestor = ancestor.parent
        }
        val world = obj.transform.getWorldMatrix()
        val parentWorld = parent?.transform?.getWorldMatrix() ?: Matrix4f()
        val local =
            if (preserveWorld) {
                require(abs(parentWorld.determinant()) > MATRIX_EPSILON) { "Cannot preserve world transform under a zero-scale parent" }
                Matrix4f(parentWorld).invert().mul(world)
            } else {
                null
            }
        val decomposition = local?.let(::decompose)
        remove(obj)
        if (parent == null) scene.add(obj) else parent.addChild(obj)
        decomposition?.let { (position, rotation, scale) ->
            obj.transform.position.set(position)
            obj.transform.rotation.set(rotation)
            obj.transform.scale.set(scale)
        }
    }

    /** Applies a shared world-space gizmo delta to selected roots. */
    fun transformGroup(
        before: Matrix4f,
        after: Matrix4f,
    ) {
        val delta = Matrix4f(after).mul(Matrix4f(before).invert())
        val changes =
            rootsOfSelection().map { obj ->
                val world = delta.mul(obj.transform.getWorldMatrix(), Matrix4f())
                val parent = obj.transform.parent?.getWorldMatrix() ?: Matrix4f()
                require(abs(parent.determinant()) > MATRIX_EPSILON) { "Cannot transform a group under a zero-scale parent" }
                obj to decompose(parent.invert().mul(world))
            }
        changes.forEach { (obj, values) ->
            obj.transform.position.set(values.first)
            obj.transform.rotation.set(values.second)
            obj.transform.scale.set(values.third)
        }
    }

    /** Duplicates selected roots with fresh IDs and remapped internal references. */
    fun duplicate() =
        edit {
            val roots = rootsOfSelection()
            val ids = mutableMapOf<String, String>()

            fun copy(
                source: GameObject,
                preserveLink: Boolean,
            ): GameObject =
                GameObject(source.mesh, source.texture, source.name).also { clone ->
                    ids[source.id.toString()] = clone.id.toString()
                    clone.setComponents(source.components.map { it.config })
                    clone.geometryRef = source.geometryRef
                    clone.textureRef =
                        source.textureRef
                    clone.normalTexture = source.normalTexture
                    clone.prefabSourceId = if (preserveLink) source.prefabSourceId else null
                    clone.prefabLink = if (preserveLink) source.prefabLink else null
                    clone.transform.position.set(source.transform.position)
                    clone.transform.rotation.set(source.transform.rotation)
                    clone.transform.scale.set(source.transform.scale)
                    source.children.forEach { clone.addChild(copy(it, preserveLink)) }
                }
            val clones = roots.map { copy(it, it.prefabLink != null) }

            fun remap(obj: GameObject) {
                obj.components.forEach { it.config = ComponentReferences.remap(it.config, ids) }
                obj.children.forEach(::remap)
            }
            clones.forEach(::remap)
            roots.zip(clones).forEach { (source, clone) ->
                clone.name += " Copy"
                val parent = objects().firstOrNull { source in it.children }
                if (parent == null) scene.add(clone) else parent.addChild(clone)
            }
            selectedId = clones.lastOrNull()?.id
            selectedIds.clear()
            selectedIds.addAll(clones.map { it.id })
        }

    /** Starts playback from the committed edit state. */
    fun play() {
        if (mode == RunMode.EDIT) {
            commit()
            playSnapshot = baseline
            restore(baseline)
        }
        runState.mode = RunMode.PLAY
    }

    /** Pauses simulation. */
    fun pause() {
        if (mode == RunMode.PLAY) runState.mode = RunMode.PAUSED
    }

    /** Requests one simulation step while paused. */
    fun step() = runState.requestStep()

    /** Consumes a pending single-step request. */
    fun consumeStep(): Boolean = runState.consumeStep()

    /** Stops playback and restores the edit state. */
    fun stop() {
        playSnapshot?.let(restore)
        playSnapshot = null
        runState.clearStep()
        runState.mode = RunMode.EDIT
    }

    /**
     * Plays the scene that [replace] puts in place of the current one, which becomes the state [stop] returns to.
     * [replace] runs before anything else changes, so if it throws without touching the scene, playback carries on.
     */
    fun replacePlaying(replace: () -> Unit) {
        replace()
        playSnapshot = null
        runState.clearStep()
        runState.mode = RunMode.EDIT
        reset()
        play()
    }

    companion object {
        private const val HISTORY_LIMIT = 100
        private const val MATRIX_EPSILON = 0.0001f
        private const val SHEAR_EPSILON = 0.001f

        private fun decompose(matrix: Matrix4f): Triple<Vector3f, Vector3f, Vector3f> {
            val scale = matrix.getScale(Vector3f())
            require(
                scale.x > MATRIX_EPSILON && scale.y > MATRIX_EPSILON && scale.z > MATRIX_EPSILON,
            ) { "Cannot preserve a zero-scale transform" }
            if (matrix.determinant() < 0f) scale.x = -scale.x
            val rotation =
                Matrix4f(matrix)
                    .scale(1f / scale.x, 1f / scale.y, 1f / scale.z)
                    .getEulerAnglesXYZ(Vector3f())
                    .mul((180.0 / Math.PI).toFloat())
            val position = matrix.getTranslation(Vector3f())
            val rebuilt =
                Matrix4f()
                    .translate(position)
                    .rotateX(Math.toRadians(rotation.x.toDouble()).toFloat())
                    .rotateY(
                        Math.toRadians(rotation.y.toDouble()).toFloat(),
                    ).rotateZ(Math.toRadians(rotation.z.toDouble()).toFloat())
                    .scale(scale)
            require(
                matrix.equals(rebuilt, SHEAR_EPSILON),
            ) { "World transform would require shear; use local reparent or adjust parent scale" }
            return Triple(position, rotation, scale)
        }
    }
}
