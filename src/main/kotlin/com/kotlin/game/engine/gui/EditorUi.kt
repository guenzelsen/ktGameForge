package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.GeometryTypes

import com.kotlin.game.engine.scene.*
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneFiles
import com.kotlin.game.engine.scene.ScenePersistence
import com.kotlin.game.engine.scene.AssetManager
import imgui.ImGui
import imgui.flag.ImGuiTreeNodeFlags
import imgui.type.ImString
import java.nio.file.Path

/** Draws the scene hierarchy, inspector, and editor controls. */
class EditorUi(private val scene: Scene, private val assets: AssetManager, initialPath: Path? = null, private val onSceneReplaced: () -> Unit = {}) {
    val session = EditorSession(scene) { file ->
        ScenePersistence.apply(scene, file, assets)
        onSceneReplaced()
    }
    private var selectedObject: GameObject?
        get() = session.selected
        set(value) { session.selectedId = value?.id }
    private val prefabPath = ImString(512)
    private val componentInspector = ComponentInspector(assets)
    private val renameInput = ImString(256)
    private var renameObject: GameObject? = null
    private val catalog = javaClass.getResourceAsStream("/assets.txt")?.bufferedReader()?.use { it.readLines() }.orEmpty()
    private var currentPath: Path? = initialPath
    private val dirty get() = session.dirty
    private var errorMessage: String? = null
    private val pathInput = ImString(512)
    private var showOpen = false
    private var showSaveAs = false
    private var pendingNew = false
    private var pendingOpen = false

    /** Draws the editor panels for the current scene. */
    fun render() {
        ImGui.begin("Scene Hierarchy")
        ImGui.beginDisabled(session.mode != EditorSession.Mode.EDIT)
        ImGui.text(if (dirty) "Unsaved changes *" else "Saved")
        if (ImGui.button("New")) {
            if (dirty) pendingNew = true else newScene()
        }
        ImGui.sameLine()
        if (ImGui.button("Open")) showOpen = true
        ImGui.sameLine()
        if (ImGui.button("Save")) save()
        ImGui.sameLine()
        if (ImGui.button("Save As")) showSaveAs = true
        ImGui.text(currentPath?.toString() ?: "Untitled scene")
        errorMessage?.let { ImGui.textColored(1f, 0.45f, 0.45f, 1f, it) }
        if (pendingNew) {
            ImGui.text("Discard unsaved changes and create a new scene?")
            if (ImGui.button("Discard and New")) { newScene(); pendingNew = false }
            ImGui.sameLine()
            if (ImGui.button("Cancel New")) pendingNew = false
        }
        if (showOpen || showSaveAs) {
            ImGui.inputText("Scene path", pathInput)
            if (showOpen && ImGui.button("Load scene")) {
                if (dirty && !pendingOpen) pendingOpen = true else open()
            }
            if (pendingOpen) {
                ImGui.text("Discard unsaved changes and open this scene?")
                if (ImGui.button("Discard and Open")) open()
                ImGui.sameLine()
                if (ImGui.button("Cancel Open")) pendingOpen = false
            }
            if (showSaveAs && ImGui.button("Write scene")) saveAs()
        }

        if (ImGui.button("Create Empty")) session.create(GameObject(null, name = "Empty"))
        ImGui.sameLine()
        if (ImGui.button("Cube")) createGeometry(GeometryTypes.CUBE)
        if (ImGui.button("Floor")) createGeometry(GeometryTypes.FLOOR)
        ImGui.sameLine()
        if (ImGui.button("Undo")) session.undo()
        ImGui.sameLine()
        if (ImGui.button("Redo")) session.redo()
        if (ImGui.button("Duplicate")) session.duplicate()
        ImGui.sameLine()
        if (ImGui.button("Delete")) session.delete()
        for (obj in scene.gameObjects) {
            drawObjectNode(obj)
        }

        if (ImGui.isMouseClicked(0) && ImGui.isWindowHovered() && !ImGui.isAnyItemHovered()) {
            selectedObject = null
        }
        ImGui.endDisabled()
        ImGui.end()

        ImGui.begin("Inspector")
        ImGui.beginDisabled(session.mode != EditorSession.Mode.EDIT)
        if (selectedObject != null) {
            drawInspector(selectedObject!!)
        } else {
            ImGui.text("No object selected.")
        }
        ImGui.endDisabled()
        ImGui.end()
        ImGui.begin("Assets")
        ImGui.beginDisabled(session.mode != EditorSession.Mode.EDIT)
        ImGui.inputText("Prefab path", prefabPath)
        if (ImGui.button("Save selected prefab")) {
            try {
                val obj = requireNotNull(selectedObject) { "Select an object first" }
                SceneFiles.write(Path.of(prefabPath.get()), SceneFile(objects = listOf(ScenePersistence.captureObject(obj))))
            } catch (e: Exception) { errorMessage = e.message }
        }
        if (ImGui.button("Instantiate prefab")) {
            try { session.create(ScenePersistence.buildObject(Prefabs.instantiate(SceneFiles.read(Path.of(prefabPath.get()))), assets)) }
            catch (e: Exception) { errorMessage = e.message }
        }
        for (path in catalog.filter { it.endsWith(".prefab.json") }) {
            if (ImGui.button("Insert $path")) {
                try { session.create(ScenePersistence.buildObject(Prefabs.instantiate(SceneFiles.decode(javaClass.getResource("/$path")!!.readText())), assets)) }
                catch (e: Exception) { errorMessage = e.message }
            }
        }
        ImGui.text("Models (insert all meshes)")
        for (path in catalog.filter { it.endsWith(".obj", true) }) {
            if (ImGui.button(path)) {
                try { session.create(assets.modelObject(path)) }
                catch (error: Exception) { errorMessage = error.message }
            }
        }
        ImGui.endDisabled()
        ImGui.end()
        if (!ImGui.isAnyItemActive() && !imgui.extension.imguizmo.ImGuizmo.isUsing()) session.commit()
    }

    private fun drawObjectNode(obj: GameObject) {
        // Flags: Is this node selected? Does it have children?
        var flags = ImGuiTreeNodeFlags.OpenOnArrow
        if (selectedObject == obj) {
            flags = flags or ImGuiTreeNodeFlags.Selected
        }

        // If no children, make it a "Leaf" (bullet point), otherwise a "Node" (arrow)
        if (obj.children.isEmpty()) {
            flags = flags or ImGuiTreeNodeFlags.Leaf
        }

        // Draw the tree node
        // The '##id' trick tells ImGui that "Cactus##123" and "Cactus##456" are different
        val isOpen = ImGui.treeNodeEx("${obj.name}##${obj.id}", flags)

        if (ImGui.isItemClicked()) {
            selectedObject = obj
        }

        if (isOpen) {
            for (child in obj.children) {
                drawObjectNode(child)
            }
            ImGui.treePop()
        }
    }

    private fun drawInspector(obj: GameObject) {
        if (renameObject !== obj) { renameInput.set(obj.name); renameObject = obj }
        if (ImGui.inputText("Name", renameInput)) obj.name = renameInput.get()
        if (ImGui.beginCombo("Parent", obj.transform.parent?.let { parent -> session.objects().firstOrNull { it.transform === parent }?.name } ?: "Scene root")) {
            if (ImGui.selectable("Scene root")) session.reparent(null)
            for (parent in session.objects()) {
                if (parent !== obj && ImGui.selectable("${parent.name}##parent${parent.id}")) {
                    try { session.reparent(parent) } catch (error: IllegalArgumentException) { errorMessage = error.message }
                }
            }
            ImGui.endCombo()
        }
        ImGui.textWrapped("ID: ${obj.id}")
        ImGui.textWrapped("Reparenting keeps the local transform.")
        ImGui.separator()

        // TRANSFORM CONTROLS
        // We need float arrays for ImGui to write into
        val pos = floatArrayOf(obj.transform.position.x, obj.transform.position.y, obj.transform.position.z)
        val rot = floatArrayOf(obj.transform.rotation.x, obj.transform.rotation.y, obj.transform.rotation.z)
        val scale = floatArrayOf(obj.transform.scale.x, obj.transform.scale.y, obj.transform.scale.z)

        if (ImGui.dragFloat3("Position", pos, 0.1f)) {
            obj.transform.position.set(pos[0], pos[1], pos[2])
        }

        if (ImGui.dragFloat3("Rotation", rot, 1.0f)) {
            obj.transform.rotation.set(rot[0], rot[1], rot[2])
        }

        if (ImGui.dragFloat3("Scale", scale, 0.1f)) {
            obj.transform.scale.set(scale[0], scale[1], scale[2])
        }

        ImGui.separator()

        componentInspector.render(obj, scene)

        // PHYSICS CONTROLS
        // ImGui.checkbox returns true if the value changed
        if (ImGui.checkbox("Use Gravity", obj.useGravity)) {
            obj.useGravity = !obj.useGravity
        }
    }

    private fun createGeometry(type: String) {
        val file = ObjectFile(java.util.UUID.randomUUID().toString(), if (type == GeometryTypes.CUBE) "Cube" else "Floor",
            geometry = GeometryFile(type, size = if (type == GeometryTypes.FLOOR) 10f else null))
        session.create(ScenePersistence.buildObject(file, assets))
    }

    private fun newScene() {
        onSceneReplaced()
        scene.cleanup()
        scene.gameObjects.clear()
        scene.settings = SceneSettings()
        scene.skybox = null
        scene.skyboxRefs = null
        selectedObject = null
        currentPath = null
        session.reset()
        errorMessage = null
    }

    private fun open() {
        try {
            val path = Path.of(pathInput.get()).toAbsolutePath().normalize()
            val file = SceneFiles.read(path)
            ScenePersistence.apply(scene, file, assets)
            onSceneReplaced()
            selectedObject = null
            currentPath = path
            session.reset()
            errorMessage = null
            showOpen = false
            pendingOpen = false
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not open scene"
        }
    }

    private fun save() {
        if (currentPath == null) { showSaveAs = true; return }
        try {
            SceneFiles.write(currentPath!!, ScenePersistence.capture(scene))
            session.markSaved()
            errorMessage = null
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not save scene"
        }
    }

    private fun saveAs() {
        try {
            val path = Path.of(pathInput.get()).toAbsolutePath().normalize()
            SceneFiles.write(path, ScenePersistence.capture(scene))
            currentPath = path
            session.markSaved()
            errorMessage = null
            showSaveAs = false
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not save scene"
        }
    }
}
