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
import com.kotlin.game.engine.input.Input
import org.lwjgl.glfw.GLFW.*
import java.util.UUID
import java.nio.file.Path

/** Draws the scene hierarchy, inspector, and editor controls. */
class EditorUi(private val scene: Scene, private val assets: AssetManager, initialPath: Path? = null, private val onSceneReplaced: () -> Unit = {}, private val input: Input? = null, private val preferences: EditorPreferences? = null, private val onExit: () -> Unit = {}) {
    val session = EditorSession(scene) { file ->
        ScenePersistence.apply(scene, file, assets)
        onSceneReplaced()
    }
    private var selectedObject: GameObject?
        get() = session.selected
        set(value) { session.selectedId = value?.id }
    private val prefabPath = ImString(512)
    private val componentInspector = ComponentInspector(assets)
    private val assetPanel = AssetBrowserPanel(assets, session) { errorMessage = it }
    private val renameInput = ImString(256)
    private var renameObject: GameObject? = null
    private val catalog = javaClass.getResourceAsStream("/assets.txt")?.bufferedReader()?.use { it.readLines() }.orEmpty()
    private val documents = EditorDocuments(scene, assets, session, initialPath, onSceneReplaced)
    private val currentPath: Path? get() = documents.currentPath
    private val dirty get() = session.dirty
    private var errorMessage: String? = null
    private val pathInput = ImString(512)
    private var showOpen = false
    private var showSaveAs = false
    private var pendingNew = false
    private var pendingOpen = false
    private val projectPathInput = ImString(512)
    private val exportPathInput = ImString(512)
    private var showExport = false
    private var showProjectPath = false
    private var pendingProject: Boolean? = null
    private var pendingClose = false
    private var closeConfirmed = false
    private var recoveryOffer = (initialPath ?: preferences?.untitledScenePath)?.takeIf(SceneRecovery::available)
    private var lastRecoveryRevision = session.revision
    private var lastRecoveryTime = System.nanoTime()
    private val hierarchySearch = ImString(256)
    private var preserveWorld = true
    private var pendingEdit = false

    /** Intercepts a window close while editable work is unsaved. */
    fun requestClose(): Boolean {
        if (session.mode != EditorSession.Mode.EDIT) session.stop()
        if (closeConfirmed || !dirty) return false
        pendingClose = true
        return true
    }

    /** Draws the editor panels for the current scene. */
    fun render() {
        ImGui.begin("Scene Hierarchy")
        shortcuts()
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
        ImGui.text(assets.project?.root?.toString() ?: "Bundled assets")
        if (assets.project != null && ImGui.button("Validate / Export Project")) showExport = !showExport
        if (showExport && assets.project != null) {
            ImGui.inputText("Export folder", exportPathInput)
            if (ImGui.button("Validate project")) {
                val issues = ProjectExports.validate(assets.project!!)
                errorMessage = if (issues.isEmpty()) "Project validation passed" else issues.joinToString("\n")
            }
            ImGui.sameLine()
            if (ImGui.button("Export playable project")) {
                try {
                    require(!dirty) { "Save the scene before exporting" }
                    val destination = Path.of(exportPathInput.get())
                    errorMessage = "Exported to ${ProjectExports.export(assets.project!!, destination)}"
                } catch (error: Exception) { errorMessage = error.message ?: "Export failed" }
            }
        }
        if (ImGui.button("New Project")) showProjectPath = true
        ImGui.sameLine()
        if (ImGui.button("Open Project")) showProjectPath = true
        if (showProjectPath) {
            ImGui.inputText("Project folder or project.json", projectPathInput)
            if (ImGui.button("Create project")) switchProject(true)
            ImGui.sameLine()
            if (ImGui.button("Load project")) switchProject(false)
        }
        preferences?.data?.recentProjects?.takeIf { it.isNotEmpty() }?.let { recent ->
            if (ImGui.beginCombo("Recent projects", "Choose project")) {
                recent.forEach { project -> if (ImGui.selectable(project)) { projectPathInput.set(project); switchProject(false) } }
                ImGui.endCombo()
            }
        }
        if (pendingProject != null) {
            ImGui.textWrapped("Save unsaved work before switching projects?")
            if (ImGui.button("Save and Switch")) { save(); if (!dirty) { projectAction(pendingProject!!); pendingProject = null } }
            ImGui.sameLine()
            if (ImGui.button("Discard and Switch")) { projectAction(pendingProject!!, true); pendingProject = null }
            ImGui.sameLine()
            if (ImGui.button("Cancel Switch")) pendingProject = null
        }
        if (pendingClose) {
            ImGui.textWrapped("Save unsaved work before closing?")
            if (ImGui.button("Save and Close")) { save(); if (!dirty) { pendingClose = false; closeConfirmed = true; onExit() } }
            ImGui.sameLine()
            if (ImGui.button("Discard and Close")) { discardRecovery(); pendingClose = false; closeConfirmed = true; onExit() }
            ImGui.sameLine()
            if (ImGui.button("Cancel Close")) pendingClose = false
        }
        recoveryOffer?.let { path ->
            ImGui.textWrapped("Recovery snapshot found for $path")
            if (ImGui.button("Recover work")) {
                try { session.recover(SceneRecovery.read(path)); onSceneReplaced(); recoveryOffer = null }
                catch (error: Exception) { errorMessage = error.message }
            }
            ImGui.sameLine()
            if (ImGui.button("Ignore recovery")) recoveryOffer = null
        }
        errorMessage?.let { ImGui.textColored(1f, 0.45f, 0.45f, 1f, it) }
        scene.prefabDiagnostics.forEach { ImGui.textWrapped("Scene issue: $it") }
        if (pendingNew) {
            ImGui.text("Save unsaved changes before creating a new scene?")
            if (ImGui.button("Save and New")) { save(); if (!dirty) { newScene(); pendingNew = false } }
            ImGui.sameLine()
            if (ImGui.button("Discard and New")) { discardRecovery(); newScene(); pendingNew = false }
            ImGui.sameLine()
            if (ImGui.button("Cancel New")) pendingNew = false
        }
        if (showOpen || showSaveAs) {
            ImGui.inputText("Scene path", pathInput)
            if (showOpen && ImGui.button("Load scene")) {
                if (dirty && !pendingOpen) pendingOpen = true else open()
            }
            if (pendingOpen) {
                ImGui.text("Save unsaved changes before opening this scene?")
                if (ImGui.button("Save and Open")) { save(); if (!dirty) open() }
                ImGui.sameLine()
                if (ImGui.button("Discard and Open")) open(true)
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
        if (ImGui.button("Undo")) historyAction { session.undo() }
        ImGui.sameLine()
        if (ImGui.button("Redo")) historyAction { session.redo() }
        if (ImGui.button("Duplicate")) session.duplicate()
        ImGui.sameLine()
        if (ImGui.button("Delete")) session.delete()
        drawObjectives()
        ImGui.inputText("Find objects", hierarchySearch)
        if (ImGui.checkbox("Preserve world on reparent", preserveWorld)) preserveWorld = !preserveWorld
        ImGui.button("Scene root (drop here)")
        if (ImGui.beginDragDropTarget()) {
            ImGui.acceptDragDropPayload("SCENE_OBJECT", String::class.java)?.let { id ->
                try { session.selectedId = UUID.fromString(id); session.reparent(null, preserveWorld); errorMessage = null }
                catch (error: Exception) { errorMessage = error.message }
            }
            ImGui.endDragDropTarget()
        }
        for (obj in scene.gameObjects.toList()) drawObjectNode(obj)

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
                val path = Path.of(prefabPath.get()).toAbsolutePath().normalize()
                SceneFiles.write(path, SceneFile(objects = listOf(ScenePersistence.captureObject(obj).let(Prefabs::unpack))))
                assets.project?.registerPrefab(path)
                errorMessage = null
            } catch (e: Exception) { errorMessage = e.message }
        }
        if (ImGui.button("Instantiate linked")) {
            try {
                val path = Path.of(prefabPath.get()).toAbsolutePath().normalize()
                val file = SceneFiles.read(path)
                val asset = assets.project?.registerPrefab(path)?.let(assets.project!!::reference) ?: path.toString()
                session.create(ScenePersistence.buildObject(Prefabs.instantiate(file, asset), assets))
                errorMessage = null
            } catch (e: Exception) { errorMessage = e.message }
        }
        ImGui.sameLine()
        if (ImGui.button("Instantiate copy")) {
            try { session.create(ScenePersistence.buildObject(Prefabs.instantiate(SceneFiles.read(Path.of(prefabPath.get()))), assets)) }
            catch (e: Exception) { errorMessage = e.message }
        }
        assets.project?.assets?.filter { it.type == ProjectFiles.PREFAB }?.forEach { prefab ->
            if (ImGui.button("Insert linked ${prefab.name}##${prefab.id}")) {
                try { session.create(ScenePersistence.buildObject(Prefabs.instantiate(SceneFiles.read(assets.project!!.resolve(prefab.path)), assets.project!!.reference(prefab)), assets)) }
                catch (e: Exception) { errorMessage = e.message }
            }
        }
        assetPanel.render()
        if (ImGui.treeNode("Bundled samples")) {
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
            ImGui.treePop()
        }
        ImGui.endDisabled()
        ImGui.end()
        if (pendingEdit && !ImGui.isAnyItemActive() && !imgui.extension.imguizmo.ImGuizmo.isUsing()) { session.commit(); pendingEdit = false }
        autosaveRecovery()
    }

    private fun switchProject(create: Boolean) {
        if (dirty) pendingProject = create else projectAction(create)
    }

    private fun drawObjectives() {
        if (!ImGui.collapsingHeader("Scene objectives")) return
        val settings = scene.settings
        val exitText = ImString(settings.exitText, 256)
        if (ImGui.inputText("Exit instruction", exitText)) {
            scene.settings = scene.settings.copy(exitText = exitText.get()); pendingEdit = true
        }
        val completionText = ImString(scene.settings.completionText, 256)
        if (ImGui.inputText("Completion text", completionText)) {
            scene.settings = scene.settings.copy(completionText = completionText.get()); pendingEdit = true
        }
        if (ImGui.button("Add objective")) {
            scene.settings = scene.settings.copy(objectives = scene.settings.objectives + ObjectiveSettings("Open the next gate."))
            session.commit()
        }
        scene.settings.objectives.toList().forEachIndexed { index, objective ->
            ImGui.pushID(index)
            val text = ImString(objective.text, 256)
            if (ImGui.inputText("Instruction", text)) {
                scene.settings = scene.settings.copy(objectives = scene.settings.objectives.toMutableList().also {
                    it[index] = objective.copy(text = text.get())
                })
                pendingEdit = true
            }
            val selectedDoor = scene.find(objective.doorId)
            if (ImGui.beginCombo("Opens after", selectedDoor?.name ?: "No door")) {
                if (ImGui.selectable("No door", objective.doorId == null)) setObjectiveDoor(index, null)
                scene.objects().filter { it.component<Door>() != null }.forEach { door ->
                    if (ImGui.selectable("${door.name}##${door.id}", objective.doorId == door.id.toString()))
                        setObjectiveDoor(index, door.id.toString())
                }
                ImGui.endCombo()
            }
            if (ImGui.button("Remove objective")) {
                scene.settings = scene.settings.copy(objectives = scene.settings.objectives.filterIndexed { i, _ -> i != index })
                session.commit()
                ImGui.popID()
                return
            }
            ImGui.popID()
        }
    }

    private fun setObjectiveDoor(index: Int, doorId: String?) {
        scene.settings = scene.settings.copy(objectives = scene.settings.objectives.toMutableList().also {
            it[index] = it[index].copy(doorId = doorId)
        })
        session.commit()
    }

    private fun projectAction(create: Boolean, discard: Boolean = false) {
        try {
            val previousPath = currentPath ?: preferences?.untitledScenePath
            val project = documents.project(Path.of(projectPathInput.get()).toAbsolutePath().normalize(), create)
            if (discard) previousPath?.let(SceneRecovery::clear)
            recoveryOffer = currentPath?.takeIf(SceneRecovery::available)
            preferences?.openedProject(project.root)
            errorMessage = null; showProjectPath = false
        } catch (error: Exception) { errorMessage = error.message ?: "Could not open project" }
    }

    private fun drawObjectNode(obj: GameObject) {
        val search = hierarchySearch.get().trim()
        if (search.isNotEmpty() && !matchesSearch(obj, search)) return
        var flags = ImGuiTreeNodeFlags.OpenOnArrow
        if (obj.id in session.selectedIds) flags = flags or ImGuiTreeNodeFlags.Selected
        if (obj.children.isEmpty()) flags = flags or ImGuiTreeNodeFlags.Leaf
        val isOpen = ImGui.treeNodeEx("${obj.name}##${obj.id}", flags)
        if (ImGui.isItemClicked()) {
            if (ImGui.getIO().keyCtrl) session.toggle(obj) else selectedObject = obj
        }
        if (ImGui.beginDragDropSource()) {
            ImGui.setDragDropPayload("SCENE_OBJECT", obj.id.toString())
            ImGui.text(obj.name)
            ImGui.endDragDropSource()
        }
        if (ImGui.beginDragDropTarget()) {
            val payload = ImGui.acceptDragDropPayload("SCENE_OBJECT", String::class.java)
            if (payload != null) {
                try {
                    val id = UUID.fromString(payload)
                    session.selectedId = id
                    session.reparent(obj, preserveWorld)
                    errorMessage = null
                } catch (error: Exception) { errorMessage = error.message }
            }
            ImGui.endDragDropTarget()
        }
        if (isOpen) { obj.children.toList().forEach(::drawObjectNode); ImGui.treePop() }
    }

    private fun prefabRoot(obj: GameObject): GameObject? {
        var current: GameObject? = obj
        while (current != null) {
            if (current.prefabLink != null) return current
            val parent = current.transform.parent
            current = session.objects().firstOrNull { it.transform === parent }
        }
        return null
    }

    private fun prefabDocumentPath(asset: String): Path {
        if (asset.startsWith("asset:")) {
            val project = requireNotNull(assets.project) { "Missing project for prefab $asset" }
            return project.resolve(project.asset(asset.removePrefix("asset:")).path)
        }
        return Path.of(asset)
    }

    private fun loadPrefab(asset: String): SceneFile = SceneFiles.read(prefabDocumentPath(asset))
    private fun savePrefab(asset: String, file: SceneFile) = SceneFiles.write(prefabDocumentPath(asset), file)

    private fun matchesSearch(obj: GameObject, query: String): Boolean =
        obj.name.contains(query, true) || obj.children.any { matchesSearch(it, query) }

    private fun drawInspector(obj: GameObject) {
        if (renameObject !== obj) { renameInput.set(obj.name); renameObject = obj }
        if (ImGui.inputText("Name", renameInput)) { obj.name = renameInput.get(); pendingEdit = true }
        if (ImGui.beginCombo("Parent", obj.transform.parent?.let { parent -> session.objects().firstOrNull { it.transform === parent }?.name } ?: "Scene root")) {
            if (ImGui.selectable("Scene root")) session.reparent(null, preserveWorld)
            for (parent in session.objects()) {
                if (parent !== obj && ImGui.selectable("${parent.name}##parent${parent.id}")) {
                    try { session.reparent(parent, preserveWorld) } catch (error: IllegalArgumentException) { errorMessage = error.message }
                }
            }
            ImGui.endCombo()
        }
        val prefabRoot = prefabRoot(obj)
        prefabRoot?.prefabLink?.let { link ->
            val rootFile = ScenePersistence.captureObject(prefabRoot)
            ImGui.textWrapped("Linked prefab: ${link.asset}")
            val changed = Prefabs.overrides(rootFile)
            ImGui.textWrapped("Overrides: ${if (changed.isEmpty()) "None" else changed.joinToString()}")
            if (ImGui.button("Revert instance")) {
                try { val file = loadPrefab(link.asset); session.replaceObjects { if (it.id == rootFile.id) Prefabs.revert(rootFile, file) else it }; errorMessage = null }
                catch (error: Exception) { errorMessage = error.message }
            }
            ImGui.sameLine()
            if (ImGui.button("Apply to prefab")) {
                try {
                    val source = Prefabs.asSource(rootFile)
                    val path = prefabDocumentPath(link.asset)
                    val previous = java.nio.file.Files.readString(path)
                    val updated = SceneFiles.encode(SceneFile(objects = listOf(source)))
                    val nextFile = SceneFiles.decode(updated)
                    require(nextFile != SceneFiles.read(path)) { "No prefab changes to apply" }
                    session.objects().filter { it.prefabLink?.asset == link.asset }.forEach {
                        Prefabs.refresh(ScenePersistence.captureObject(it), nextFile)
                    }
                    savePrefab(link.asset, nextFile)
                    try {
                        session.replaceObjects { if (it.prefabLink?.asset == link.asset) Prefabs.refresh(it, nextFile) else it }
                        session.attachExternalEdit(
                            revert = { require(java.nio.file.Files.readString(path) == updated) { "Prefab source changed outside the editor" }; AtomicFiles.write(path, previous) },
                            apply = { require(java.nio.file.Files.readString(path) == previous) { "Prefab source changed outside the editor" }; AtomicFiles.write(path, updated) },
                        )
                    } catch (error: Exception) {
                        AtomicFiles.write(path, previous)
                        throw error
                    }
                    errorMessage = null
                } catch (error: Exception) { errorMessage = error.message }
            }
            ImGui.sameLine()
            if (ImGui.button("Unpack")) session.replaceObjects { if (it.id == rootFile.id) Prefabs.unpack(it) else it }
            if (ImGui.button("Refresh linked instances")) {
                try {
                    val source = loadPrefab(link.asset)
                    session.replaceObjects { if (it.prefabLink?.asset == link.asset) Prefabs.refresh(it, source) else it }
                    errorMessage = null
                } catch (error: Exception) { errorMessage = error.message }
            }
        }
        scene.prefabDiagnostics.forEach { ImGui.textWrapped("Scene issue: $it") }
        ImGui.textWrapped("ID: ${obj.id}")
        ImGui.textWrapped(if (preserveWorld) "Reparenting preserves world position when the transform has no shear." else "Reparenting keeps the local transform.")
        ImGui.separator()

        // TRANSFORM CONTROLS
        // We need float arrays for ImGui to write into
        val pos = floatArrayOf(obj.transform.position.x, obj.transform.position.y, obj.transform.position.z)
        val rot = floatArrayOf(obj.transform.rotation.x, obj.transform.rotation.y, obj.transform.rotation.z)
        val scale = floatArrayOf(obj.transform.scale.x, obj.transform.scale.y, obj.transform.scale.z)

        if (ImGui.dragFloat3("Position", pos, 0.1f)) {
            obj.transform.position.set(pos[0], pos[1], pos[2]); pendingEdit = true
        }

        if (ImGui.dragFloat3("Rotation", rot, 1.0f)) {
            obj.transform.rotation.set(rot[0], rot[1], rot[2]); pendingEdit = true
        }

        if (ImGui.dragFloat3("Scale", scale, 0.1f)) {
            obj.transform.scale.set(scale[0], scale[1], scale[2]); pendingEdit = true
        }

        ImGui.separator()

        if (componentInspector.render(obj, scene)) pendingEdit = true

    }

    private fun createGeometry(type: String) {
        val file = ObjectFile(java.util.UUID.randomUUID().toString(), if (type == GeometryTypes.CUBE) "Cube" else "Floor",
            geometry = GeometryFile(type, size = if (type == GeometryTypes.FLOOR) 10f else null))
        session.create(ScenePersistence.buildObject(file, assets))
    }

    private fun discardRecovery() {
        (currentPath ?: preferences?.untitledScenePath)?.let(SceneRecovery::clear)
    }

    private fun newScene() {
        documents.newScene(); recoveryOffer = null; errorMessage = null
    }

    private fun open(discard: Boolean = false) {
        try {
            val previousPath = currentPath ?: preferences?.untitledScenePath
            documents.openScene(Path.of(pathInput.get()))
            if (discard) previousPath?.let(SceneRecovery::clear)
            recoveryOffer = currentPath?.takeIf(SceneRecovery::available)
            errorMessage = null; showOpen = false; pendingOpen = false
        } catch (error: Exception) { errorMessage = error.message ?: "Could not open scene" }
    }

    private fun save() {
        try {
            if (!documents.save()) { showSaveAs = true; return }
            recoveryOffer = null; errorMessage = null
        } catch (error: Exception) { errorMessage = error.message ?: "Could not save scene" }
    }

    private fun saveAs() {
        try {
            documents.saveAs(Path.of(pathInput.get()))
            preferences?.untitledScenePath?.let(SceneRecovery::clear)
            recoveryOffer = null; errorMessage = null; showSaveAs = false
        } catch (error: Exception) { errorMessage = error.message ?: "Could not save scene" }
    }

    private fun shortcuts() {
        val keys = input ?: return
        if (session.mode != EditorSession.Mode.EDIT || ImGui.getIO().wantTextInput || ImGui.isAnyItemActive()) return
        val control = keys.isKeyPressed(GLFW_KEY_LEFT_CONTROL) || keys.isKeyPressed(GLFW_KEY_RIGHT_CONTROL)
        val shift = keys.isKeyPressed(GLFW_KEY_LEFT_SHIFT) || keys.isKeyPressed(GLFW_KEY_RIGHT_SHIFT)
        if (control && keys.isKeyJustPressed(GLFW_KEY_S)) save()
        if (control && keys.isKeyJustPressed(GLFW_KEY_Z)) historyAction { if (shift) session.redo() else session.undo() }
        if (control && keys.isKeyJustPressed(GLFW_KEY_Y)) historyAction { session.redo() }
        if (control && keys.isKeyJustPressed(GLFW_KEY_D)) session.duplicate()
        if (keys.isKeyJustPressed(GLFW_KEY_DELETE) && (ImGui.isWindowFocused() || ImGui.isWindowHovered())) session.delete()
    }

    private fun historyAction(action: () -> Unit) {
        try { action(); errorMessage = null }
        catch (error: Exception) { errorMessage = error.message ?: "Could not restore prefab history" }
    }

    private fun autosaveRecovery() {
        val path = currentPath ?: preferences?.untitledScenePath ?: return
        if (!dirty || session.mode != EditorSession.Mode.EDIT || session.revision == lastRecoveryRevision) return
        val now = System.nanoTime()
        if (now - lastRecoveryTime < 3_000_000_000L) return
        try {
            SceneRecovery.write(path, ScenePersistence.capture(scene))
            lastRecoveryRevision = session.revision
            lastRecoveryTime = now
        } catch (error: Exception) { errorMessage = "Recovery save failed: ${error.message}" }
    }

}
