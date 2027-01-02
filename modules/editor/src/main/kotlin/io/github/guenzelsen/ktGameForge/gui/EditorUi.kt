package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.flag.ImGuiTreeNodeFlags
import imgui.flag.ImGuiWindowFlags
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.io.AtomicFiles
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.persistence.Prefabs
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.ObjectiveSettings
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import org.lwjgl.glfw.GLFW.*
import java.nio.file.Path
import kotlin.uuid.Uuid

/** Draws the scene hierarchy, inspector, and editor controls. */
class EditorUi(
    private val scene: Scene,
    private val assets: AssetManager,
    initialPath: Path? = null,
    private val onSceneReplaced: () -> Unit = {},
    private val input: InputState? = null,
    private val preferences: EditorPreferences? = null,
    private val onExit: () -> Unit = {},
    private val gui: GuiSystem,
    audio: AudioOutput? = null,
) {
    private enum class NoticeKind { SUCCESS, WARNING, ERROR }

    val session =
        EditorSession(scene) { file ->
            ScenePersistence.apply(scene, file, assets)
            onSceneReplaced()
        }
    private var selectedObject: GameObject?
        get() = session.selected
        set(value) {
            session.selectedId = value?.id
        }
    private val prefabPath = ImString(512)
    private val componentInspector = ComponentInspector(assets)

    init {
        session.restorePreview = componentInspector.animation::restore
    }

    /** Captures [obj] after putting any timeline preview back, so previewed poses never reach saved documents. */
    private fun captureObject(obj: GameObject): ObjectFile {
        componentInspector.animation.restore()
        return ScenePersistence.captureObject(obj)
    }

    private val assetPanel = AssetBrowserPanel(assets, session, gui, { errorMessage = it }, audio, { notice(it, NoticeKind.WARNING) })
    private val sounds = SoundChoices(assets)
    private val renameInput = ImString(256)
    private var renameObject: GameObject? = null
    private val catalog =
        javaClass
            .getResourceAsStream("/assets.txt")
            ?.bufferedReader()
            ?.use { it.readLines() }
            .orEmpty()
    private val documents = EditorDocuments(scene, assets, session, initialPath, onSceneReplaced)
    private val currentPath: Path? get() = documents.currentPath
    private val dirty get() = session.dirty
    private var noticeKind = NoticeKind.ERROR
    private var errorMessage: String? = null
        set(value) {
            field = value
            if (value != null) noticeKind = NoticeKind.ERROR
        }

    /** Shows a warning in the message area. */
    fun warn(message: String) = notice(message, NoticeKind.WARNING)

    private fun notice(
        message: String,
        kind: NoticeKind,
    ) {
        errorMessage = message
        noticeKind = kind
    }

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
    private val recovery = RecoveryOffers(preferences?.untitledScenePath, initialPath)
    private var lastRecoveryRevision = session.revision
    private var lastRecoveryTime = System.nanoTime()
    private val hierarchySearch = ImString(256)
    private var preserveWorld = true
    private var pendingEdit = false
    private var showSceneSettings = false
    private var showProjectSettings = false
    private val projectSettings = ProjectSettingsPanel()

    /** Whether the editor closes to show the project overview, instead of ending the program. */
    var overviewRequested = false
        private set

    /** Whether the open question about unsaved work belongs to a return to the project overview. */
    private var overviewPending = false

    private fun leaveForOverview() {
        overviewPending = dirty
        if (!dirty) exit(toOverview = true) else pendingClose = true
    }

    private fun exit(toOverview: Boolean) {
        overviewRequested = toOverview
        onExit()
    }

    /** Intercepts a window close while editable work is unsaved. */
    fun requestClose(): Boolean {
        if (session.mode != RunMode.EDIT) session.stop()
        if (closeConfirmed || !dirty) return false
        overviewPending = false
        pendingClose = true
        return true
    }

    /** Draws the editor panels for the current scene. */
    fun render() {
        shortcuts()
        drawMenu()
        drawFileDialogs()
        drawConsole()
        ImGui.begin("Scene Hierarchy")
        ImGui.beginDisabled(session.mode != RunMode.EDIT)
        val inlineHistory = ImGui.getContentRegionAvailX() >= 225f * gui.uiScale
        if (EditorControls.button("+ Create", "Add an empty object or built-in shape")) ImGui.openPopup("Create object")
        if (inlineHistory) ImGui.sameLine()
        if (EditorControls.button("< Undo", "Undo the last edit (Ctrl+Z)")) historyAction { session.undo() }
        if (inlineHistory) ImGui.sameLine()
        if (EditorControls.button("> Redo", "Redo the last undone edit (Ctrl+Y)")) historyAction { session.redo() }
        if (ImGui.beginPopup("Create object")) {
            if (ImGui.menuItem("Empty")) session.create(GameObject(null, name = "Empty"))
            if (ImGui.menuItem("Cube")) createGeometry(GeometryTypes.CUBE)
            if (ImGui.menuItem("Floor")) createGeometry(GeometryTypes.FLOOR)
            if (ImGui.menuItem("Ramp")) createGeometry(GeometryTypes.WEDGE)
            ImGui.endPopup()
        }
        ImGui.setNextItemWidth(-1f)
        ImGui.inputTextWithHint("##hierarchy-search", "Search hierarchy", hierarchySearch)
        if (ImGui.checkbox("Preserve world", preserveWorld)) preserveWorld = !preserveWorld
        EditorControls.tooltip("Keep an object's world transform when reparenting")
        ImGui.button("Scene root")
        EditorControls.tooltip("Drop an object here to move it to the scene root")
        if (ImGui.beginDragDropTarget()) {
            ImGui.acceptDragDropPayload("SCENE_OBJECT", String::class.java)?.let { id ->
                try {
                    session.selectedId = Uuid.parse(id)
                    session.reparent(null, preserveWorld)
                    errorMessage = null
                } catch (
                    error: Exception,
                ) {
                    errorMessage = error.message
                }
            }
            ImGui.endDragDropTarget()
        }
        for (obj in scene.gameObjects.toList()) drawObjectNode(obj)

        if (ImGui.isMouseClicked(0) && ImGui.isWindowHovered() && !ImGui.isAnyItemHovered()) {
            selectedObject = null
        }
        ImGui.endDisabled()
        ImGui.end()

        if (showSceneSettings) {
            ImGui.begin("Scene Settings")
            ImGui.beginDisabled(session.mode != RunMode.EDIT)
            drawMusic()
            drawObjectives()
            ImGui.endDisabled()
            if (ImGui.button("Close##scene-settings")) showSceneSettings = false
            ImGui.end()
        }

        ImGui.begin("Inspector")
        ImGui.beginDisabled(session.mode != RunMode.EDIT)
        if (selectedObject != null) {
            drawInspector(selectedObject!!)
        } else {
            ImGui.text("No object selected.")
        }
        ImGui.endDisabled()
        ImGui.end()
        assetPanel.poll()
        ImGui.begin("Assets")
        ImGui.beginDisabled(session.mode != RunMode.EDIT)
        assetPanel.render()
        if (ImGui.collapsingHeader("Prefab actions")) {
            ImGui.inputText("Prefab path", prefabPath)
            if (ImGui.button("Save selected prefab")) {
                try {
                    val obj = requireNotNull(selectedObject) { "Select an object first" }
                    val path = Path.of(prefabPath.get()).toAbsolutePath().normalize()
                    SceneFiles.write(path, SceneFile(objects = listOf(captureObject(obj).let(Prefabs::unpack))))
                    assets.project?.registerPrefab(path)
                    errorMessage = null
                } catch (e: Exception) {
                    errorMessage = e.message
                }
            }
            if (ImGui.button("Instantiate linked")) {
                try {
                    val path = Path.of(prefabPath.get()).toAbsolutePath().normalize()
                    val file = SceneFiles.read(path)
                    val asset = assets.project?.registerPrefab(path)?.let(assets.project!!::reference) ?: path.toString()
                    session.create(ScenePersistence.buildObject(Prefabs.instantiate(file, asset), assets))
                    errorMessage = null
                } catch (e: Exception) {
                    errorMessage = e.message
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Instantiate copy")) {
                try {
                    session.create(ScenePersistence.buildObject(Prefabs.instantiate(SceneFiles.read(Path.of(prefabPath.get()))), assets))
                } catch (
                    e: Exception,
                ) {
                    errorMessage = e.message
                }
            }
            assets.project?.assets?.filter { it.type == ProjectFiles.PREFAB }?.forEach { prefab ->
                if (ImGui.button("Insert linked ${prefab.name}##${prefab.id}")) {
                    try {
                        session.create(
                            ScenePersistence.buildObject(
                                Prefabs.instantiate(
                                    SceneFiles.read(assets.project!!.resolve(prefab.path)),
                                    assets.project!!.reference(prefab),
                                ),
                                assets,
                            ),
                        )
                    } catch (
                        e: Exception,
                    ) {
                        errorMessage = e.message
                    }
                }
            }
        }
        if (ImGui.treeNode("Bundled samples")) {
            for (path in catalog.filter { it.endsWith(".prefab.json") }) {
                if (ImGui.button("Insert $path")) {
                    try {
                        session.create(
                            ScenePersistence.buildObject(
                                Prefabs.instantiate(SceneFiles.decode(javaClass.getResource("/$path")!!.readText())),
                                assets,
                            ),
                        )
                    } catch (
                        e: Exception,
                    ) {
                        errorMessage = e.message
                    }
                }
            }
            ImGui.text("Models (insert all meshes)")
            for (path in catalog.filter { it.endsWith(".obj", true) }) {
                if (ImGui.button(path)) {
                    try {
                        session.create(assets.modelObject(path))
                    } catch (error: Exception) {
                        errorMessage = error.message
                    }
                }
            }
            ImGui.treePop()
        }
        ImGui.endDisabled()
        ImGui.end()
        if (pendingEdit &&
            !ImGui.isAnyItemActive() &&
            !imgui.extension.imguizmo.ImGuizmo
                .isUsing()
        ) {
            session.commit()
            pendingEdit = false
        }
        autosaveRecovery()
    }

    private fun drawMenu() {
        if (!ImGui.beginMainMenuBar()) return
        ImGui.beginDisabled(session.mode != RunMode.EDIT)
        if (ImGui.beginMenu("File")) {
            if (ImGui.menuItem("New scene")) {
                if (dirty) pendingNew = true else newScene()
            }
            if (ImGui.menuItem("Open scene...")) showOpen = true
            if (ImGui.menuItem("Save scene", "Ctrl+S")) save()
            if (ImGui.menuItem("Save scene as...")) showSaveAs = true
            ImGui.separator()
            if (ImGui.menuItem("New project...")) showProjectPath = true
            if (ImGui.menuItem("Open project...")) showProjectPath = true
            preferences?.recentProjects?.takeIf { it.isNotEmpty() }?.let { recent ->
                if (ImGui.beginMenu("Recent projects")) {
                    recent.forEach { project ->
                        if (ImGui.menuItem(project)) {
                            projectPathInput.set(project)
                            switchProject(false)
                        }
                    }
                    ImGui.endMenu()
                }
            }
            if (assets.project != null && ImGui.menuItem("Project settings...")) showProjectSettings = true
            if (assets.project != null && ImGui.menuItem("Validate / Export...")) showExport = true
            ImGui.separator()
            if (ImGui.menuItem("Project overview")) leaveForOverview()
            ImGui.endMenu()
        }
        if (ImGui.beginMenu("Edit")) {
            if (ImGui.menuItem("Undo", "Ctrl+Z")) historyAction { session.undo() }
            if (ImGui.menuItem("Redo", "Ctrl+Y")) historyAction { session.redo() }
            if (ImGui.menuItem("Duplicate", "Ctrl+D")) session.duplicate()
            if (ImGui.menuItem("Delete", "Delete")) session.delete()
            ImGui.endMenu()
        }
        ImGui.endDisabled()
        if (ImGui.beginMenu("View")) {
            if (ImGui.menuItem("Scene settings")) {
                showSceneSettings = true
                ImGui.setWindowFocus("Scene Settings")
            }
            if (ImGui.menuItem("Console")) ImGui.setWindowFocus("Console")
            if (ImGui.menuItem("Diagnostics")) ImGui.setWindowFocus("Diagnostics")
            if (ImGui.menuItem("Reset layout")) gui.resetLayout()
            ImGui.endMenu()
        }
        ImGui.separator()
        ImGui.textUnformatted(
            "${assets.project?.title ?: "Bundled assets"} / ${currentPath?.fileName ?: "Untitled scene"}${if (dirty) " *" else ""}",
        )
        ImGui.endMainMenuBar()
    }

    private fun drawFileDialogs() {
        if (!(
                showExport ||
                    showProjectSettings ||
                    showProjectPath ||
                    pendingProject != null ||
                    pendingClose ||
                    recovery.current != null ||
                    pendingNew ||
                    showOpen ||
                    showSaveAs
            )
        ) {
            return
        }
        ImGui.begin("File actions", ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoDocking)
        assets.project?.takeIf { showProjectSettings }?.let { project ->
            projectSettings.draw(project) { errorMessage = it }
            if (ImGui.button("Close##projectSettings")) showProjectSettings = false
            ImGui.separator()
        }
        if (showExport && assets.project != null) {
            ImGui.inputText("Export folder", exportPathInput)
            if (ImGui.button("Validate project")) {
                val issues = ProjectExports.validate(assets.project!!)
                notice(
                    if (issues.isEmpty()) "Project validation passed" else issues.joinToString("\n"),
                    if (issues.isEmpty()) NoticeKind.SUCCESS else NoticeKind.WARNING,
                )
            }
            ImGui.sameLine()
            if (ImGui.button("Export playable project")) {
                try {
                    require(!dirty) { "Save the scene before exporting" }
                    val destination = Path.of(exportPathInput.get())
                    notice("Exported to ${ProjectExports.export(assets.project!!, destination)}", NoticeKind.SUCCESS)
                } catch (error: Exception) {
                    errorMessage = error.message ?: "Export failed"
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Close##export")) showExport = false
        }
        if (showProjectPath) {
            ImGui.inputText("Project folder or project.json", projectPathInput)
            if (ImGui.button("Create project")) switchProject(true)
            ImGui.sameLine()
            if (ImGui.button("Load project")) switchProject(false)
            ImGui.sameLine()
            if (ImGui.button("Cancel##project")) showProjectPath = false
        }
        if (pendingProject != null) {
            ImGui.textWrapped("Save unsaved work before switching projects?")
            if (ImGui.button("Save and Switch")) {
                save()
                if (!dirty) {
                    projectAction(pendingProject!!)
                    pendingProject = null
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Discard and Switch")) {
                projectAction(pendingProject!!, true)
                pendingProject = null
            }
            ImGui.sameLine()
            if (ImGui.button("Cancel Switch")) pendingProject = null
        }
        if (pendingClose) {
            ImGui.textWrapped("Save unsaved work before closing?")
            if (ImGui.button("Save and Close")) {
                save()
                if (!dirty) {
                    pendingClose = false
                    closeConfirmed = true
                    exit(overviewPending)
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Discard and Close")) {
                discardRecovery()
                pendingClose = false
                closeConfirmed = true
                exit(overviewPending)
            }
            ImGui.sameLine()
            if (ImGui.button("Cancel Close")) pendingClose = false
        }
        recovery.current?.let(::drawRecoveryOffer)
        if (pendingNew) {
            ImGui.text("Save unsaved changes before creating a new scene?")
            if (ImGui.button("Save and New")) {
                save()
                if (!dirty) {
                    newScene()
                    pendingNew = false
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Discard and New")) {
                discardRecovery()
                newScene()
                pendingNew = false
            }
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
                if (ImGui.button("Save and Open")) {
                    save()
                    if (!dirty) open()
                }
                ImGui.sameLine()
                if (ImGui.button("Discard and Open")) open(true)
                ImGui.sameLine()
                if (ImGui.button("Cancel Open")) pendingOpen = false
            }
            if (showSaveAs && ImGui.button("Write scene")) saveAs()
            ImGui.sameLine()
            if (ImGui.button("Cancel##scene")) {
                showOpen = false
                showSaveAs = false
                pendingOpen = false
            }
        }

        ImGui.end()
    }

    private fun drawConsole() {
        ImGui.begin("Console")
        errorMessage?.let { message ->
            when (noticeKind) {
                NoticeKind.SUCCESS -> ImGui.textColored(0.48f, 0.82f, 0.63f, 1f, message)
                NoticeKind.WARNING -> ImGui.textColored(1f, 0.78f, 0.40f, 1f, message)
                NoticeKind.ERROR -> ImGui.textColored(1f, 0.46f, 0.42f, 1f, message)
            }
        }
        if (errorMessage == null) ImGui.textDisabled("No recent messages")
        scene.prefabDiagnostics.forEach { ImGui.textColored(1f, 0.78f, 0.40f, 1f, "Scene issue: $it") }
        ImGui.end()
    }

    private fun switchProject(create: Boolean) {
        if (dirty) pendingProject = create else projectAction(create)
    }

    private fun drawMusic() {
        val music = sounds.combo("Level music", scene.settings.music, "None")
        if (music != scene.settings.music) {
            scene.settings = scene.settings.copy(music = music)
            session.commit()
        }
    }

    private fun drawObjectives() {
        if (!ImGui.collapsingHeader("Scene objectives")) return
        val settings = scene.settings
        val exitText = ImString(settings.exitText, 256)
        if (ImGui.inputText("Exit instruction", exitText)) {
            scene.settings = scene.settings.copy(exitText = exitText.get())
            pendingEdit = true
        }
        val completionText = ImString(scene.settings.completionText, 256)
        if (ImGui.inputText("Completion text", completionText)) {
            scene.settings = scene.settings.copy(completionText = completionText.get())
            pendingEdit = true
        }
        if (ImGui.button("Add objective")) {
            scene.settings = scene.settings.copy(objectives = scene.settings.objectives + ObjectiveSettings("Open the next gate."))
            session.commit()
        }
        scene.settings.objectives.toList().forEachIndexed { index, objective ->
            ImGui.pushID(index)
            val text = ImString(objective.text, 256)
            if (ImGui.inputText("Instruction", text)) {
                scene.settings =
                    scene.settings.copy(
                        objectives =
                            scene.settings.objectives.toMutableList().also {
                                it[index] = objective.copy(text = text.get())
                            },
                    )
                pendingEdit = true
            }
            val selectedDoor = scene.find(objective.doorId)
            if (ImGui.beginCombo("Opens after", selectedDoor?.name ?: "No door")) {
                if (ImGui.selectable("No door", objective.doorId == null)) setObjectiveDoor(index, null)
                scene
                    .objects()
                    .filter {
                        it.components.any { c ->
                            c is Behavior && c.config.behavior == BehaviorTypes.DOOR
                        }
                    }.forEach { door ->
                        if (ImGui.selectable("${door.name}##${door.id}", objective.doorId == door.id.toString())) {
                            setObjectiveDoor(index, door.id.toString())
                        }
                    }
                ImGui.endCombo()
            }
            val selectedCheckpoint = scene.find(objective.checkpointId)
            if (ImGui.beginCombo("Solved at checkpoint", selectedCheckpoint?.name ?: "No checkpoint")) {
                if (ImGui.selectable("No checkpoint", objective.checkpointId == null)) setObjectiveCheckpoint(index, null)
                scene
                    .objects()
                    .filter {
                        it.components.any { c ->
                            c is Behavior && c.config.behavior == BehaviorTypes.CHECKPOINT
                        }
                    }.forEach { checkpoint ->
                        if (ImGui.selectable("${checkpoint.name}##${checkpoint.id}", objective.checkpointId == checkpoint.id.toString())) {
                            setObjectiveCheckpoint(index, checkpoint.id.toString())
                        }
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

    private fun setObjectiveDoor(
        index: Int,
        doorId: String?,
    ) {
        scene.settings =
            scene.settings.copy(
                objectives =
                    scene.settings.objectives.toMutableList().also {
                        it[index] = it[index].copy(doorId = doorId)
                    },
            )
        session.commit()
    }

    private fun setObjectiveCheckpoint(
        index: Int,
        checkpointId: String?,
    ) {
        scene.settings =
            scene.settings.copy(
                objectives =
                    scene.settings.objectives.toMutableList().also {
                        it[index] = it[index].copy(checkpointId = checkpointId)
                    },
            )
        session.commit()
    }

    private fun projectAction(
        create: Boolean,
        discard: Boolean = false,
    ) {
        try {
            val previousPath = recovery.autosavePath(currentPath)
            val project = documents.project(Path.of(projectPathInput.get()).toAbsolutePath().normalize(), create)
            if (discard) previousPath?.let(::deleteRecovery)
            recovery.sceneOpened(currentPath)
            showProjectPath = false
            notice("Opened project ${project.root.fileName}", NoticeKind.SUCCESS)
            runCatching { preferences?.openedProject(project.root) }
                .onFailure { warn("Opened the project, but the project list could not be saved: ${it.message}") }
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not open project"
        }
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
                    val id = Uuid.parse(payload)
                    session.selectedId = id
                    session.reparent(obj, preserveWorld)
                    errorMessage = null
                } catch (error: Exception) {
                    errorMessage = error.message
                }
            }
            ImGui.endDragDropTarget()
        }
        if (isOpen) {
            obj.children.toList().forEach(::drawObjectNode)
            ImGui.treePop()
        }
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

    private fun savePrefab(
        asset: String,
        file: SceneFile,
    ) = SceneFiles.write(prefabDocumentPath(asset), file)

    private fun matchesSearch(
        obj: GameObject,
        query: String,
    ): Boolean = obj.name.contains(query, true) || obj.children.any { matchesSearch(it, query) }

    private fun drawInspector(obj: GameObject) {
        ImGui.pushItemWidth((ImGui.getContentRegionAvailX() * 0.58f).coerceAtLeast(110f * gui.uiScale))
        if (renameObject !== obj) {
            renameInput.set(obj.name)
            renameObject = obj
        }
        if (ImGui.inputText("Name", renameInput)) {
            obj.name = renameInput.get()
            pendingEdit = true
        }
        if (ImGui.beginCombo(
                "Parent",
                obj.transform.parent?.let { parent -> session.objects().firstOrNull { it.transform === parent }?.name } ?: "Scene root",
            )
        ) {
            if (ImGui.selectable("Scene root")) session.reparent(null, preserveWorld)
            for (parent in session.objects()) {
                if (parent !== obj && ImGui.selectable("${parent.name}##parent${parent.id}")) {
                    try {
                        session.reparent(parent, preserveWorld)
                    } catch (error: IllegalArgumentException) {
                        errorMessage = error.message
                    }
                }
            }
            ImGui.endCombo()
        }
        val prefabRoot = prefabRoot(obj)
        prefabRoot?.prefabLink?.let { link ->
            val rootFile = captureObject(prefabRoot)
            ImGui.textWrapped("Linked prefab: ${link.asset}")
            val changed = Prefabs.overrides(rootFile)
            ImGui.textWrapped("Overrides: ${if (changed.isEmpty()) "None" else changed.joinToString()}")
            if (ImGui.button("Revert instance")) {
                try {
                    val file = loadPrefab(link.asset)
                    session.replaceObjects {
                        if (it.id ==
                            rootFile.id
                        ) {
                            Prefabs.revert(rootFile, file)
                        } else {
                            it
                        }
                    }
                    errorMessage = null
                } catch (error: Exception) {
                    errorMessage = error.message
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Apply to prefab")) {
                try {
                    val source = Prefabs.asSource(rootFile)
                    val path = prefabDocumentPath(link.asset)
                    val previous =
                        java.nio.file.Files
                            .readString(path)
                    val updated = SceneFiles.encode(SceneFile(objects = listOf(source)))
                    val nextFile = SceneFiles.decode(updated)
                    require(nextFile != SceneFiles.read(path)) { "No prefab changes to apply" }
                    session.objects().filter { it.prefabLink?.asset == link.asset }.forEach {
                        Prefabs.refresh(captureObject(it), nextFile)
                    }
                    savePrefab(link.asset, nextFile)
                    try {
                        session.replaceObjects { if (it.prefabLink?.asset == link.asset) Prefabs.refresh(it, nextFile) else it }
                        session.attachExternalEdit(
                            revert = {
                                require(
                                    java.nio.file.Files
                                        .readString(path) == updated,
                                ) { "Prefab source changed outside the editor" }
                                AtomicFiles.write(path, previous)
                            },
                            apply = {
                                require(
                                    java.nio.file.Files
                                        .readString(path) == previous,
                                ) { "Prefab source changed outside the editor" }
                                AtomicFiles.write(path, updated)
                            },
                        )
                    } catch (error: Exception) {
                        AtomicFiles.write(path, previous)
                        throw error
                    }
                    errorMessage = null
                } catch (error: Exception) {
                    errorMessage = error.message
                }
            }
            ImGui.sameLine()
            if (ImGui.button("Unpack")) session.replaceObjects { if (it.id == rootFile.id) Prefabs.unpack(it) else it }
            if (ImGui.button("Refresh linked instances")) {
                try {
                    val source = loadPrefab(link.asset)
                    session.replaceObjects { if (it.prefabLink?.asset == link.asset) Prefabs.refresh(it, source) else it }
                    errorMessage = null
                } catch (error: Exception) {
                    errorMessage = error.message
                }
            }
        }
        scene.prefabDiagnostics.forEach { ImGui.textWrapped("Scene issue: $it") }
        if (ImGui.collapsingHeader("Object details")) {
            ImGui.textWrapped("ID: ${obj.id}")
            ImGui.textWrapped(
                if (preserveWorld) "Reparenting preserves world position when the transform has no shear." else "Reparenting keeps the local transform.",
            )
        }

        if (ImGui.collapsingHeader("Transform", ImGuiTreeNodeFlags.DefaultOpen)) {
            val pos = floatArrayOf(obj.transform.position.x, obj.transform.position.y, obj.transform.position.z)
            val rot = floatArrayOf(obj.transform.rotation.x, obj.transform.rotation.y, obj.transform.rotation.z)
            val scale = floatArrayOf(obj.transform.scale.x, obj.transform.scale.y, obj.transform.scale.z)

            if (ImGui.dragFloat3("Position", pos, 0.1f)) {
                obj.transform.position.set(pos[0], pos[1], pos[2])
                pendingEdit = true
            }
            if (ImGui.dragFloat3("Rotation", rot, 1.0f)) {
                obj.transform.rotation.set(rot[0], rot[1], rot[2])
                pendingEdit = true
            }
            if (ImGui.dragFloat3("Scale", scale, 0.1f)) {
                obj.transform.scale.set(scale[0], scale[1], scale[2])
                pendingEdit = true
            }
        }

        ImGui.separator()

        if (componentInspector.render(obj, scene)) pendingEdit = true
        ImGui.popItemWidth()
    }

    private fun createGeometry(type: String) {
        val name =
            when (type) {
                GeometryTypes.CUBE -> "Cube"
                GeometryTypes.WEDGE -> "Ramp"
                else -> "Floor"
            }
        val geometry = GeometryFile(type, size = if (type == GeometryTypes.FLOOR) 10f else null)
        session.create(ScenePersistence.createPrimitive(name, geometry, assets))
    }

    private fun drawRecoveryOffer(path: Path) {
        val untitled = recovery.isUntitled(path)
        ImGui.textUnformatted(if (untitled) "Unsaved work on an untitled scene was found" else "Unsaved work was found for $path")
        if (ImGui.button("Recover work")) {
            try {
                if (untitled) {
                    documents.recoverUntitled(SceneRecovery.read(path))
                } else {
                    session.recover(SceneRecovery.read(path))
                    onSceneReplaced()
                }
                recovery.close(path)
            } catch (error: Exception) {
                errorMessage = error.message ?: "Could not recover the work"
            }
        }
        ImGui.sameLine()
        if (EditorControls.button("Ignore recovery", "Keep it until newer edits of that scene are autosaved")) recovery.close(path)
        ImGui.sameLine()
        if (EditorControls.button("Delete recovery", "Delete the autosaved work for good")) {
            if (deleteRecovery(path)) recovery.close(path)
        }
    }

    private fun discardRecovery() {
        recovery.autosavePath(currentPath)?.let(::deleteRecovery)
    }

    /** Returns whether the autosaved work on [scene] is gone; a failure is shown. */
    private fun deleteRecovery(scene: Path): Boolean =
        runCatching { SceneRecovery.clear(scene) }
            .onFailure { errorMessage = "The autosaved work could not be deleted: ${it.message}" }
            .isSuccess

    private fun newScene() {
        documents.newScene()
        recovery.sceneOpened(null)
        notice("Created a new scene", NoticeKind.SUCCESS)
    }

    private fun open(discard: Boolean = false) {
        try {
            val previousPath = recovery.autosavePath(currentPath)
            documents.openScene(Path.of(pathInput.get()))
            if (discard) previousPath?.let(::deleteRecovery)
            recovery.sceneOpened(currentPath)
            notice("Opened scene ${currentPath?.fileName}", NoticeKind.SUCCESS)
            showOpen = false
            pendingOpen = false
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not open scene"
        }
    }

    private fun save() {
        try {
            if (!documents.save()) {
                showSaveAs = true
                return
            }
            currentPath?.let(recovery::close)
            notice("Saved scene ${currentPath?.fileName}", NoticeKind.SUCCESS)
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not save scene"
        }
    }

    private fun saveAs() {
        try {
            val previousPath = recovery.autosavePath(currentPath)
            documents.saveAs(Path.of(pathInput.get()))
            previousPath?.let(::deleteRecovery)
            recovery.sceneOpened(currentPath)
            notice("Saved scene ${currentPath?.fileName}", NoticeKind.SUCCESS)
            showSaveAs = false
        } catch (error: Exception) {
            errorMessage = error.message ?: "Could not save scene"
        }
    }

    private fun shortcuts() {
        val keys = input ?: return
        if (session.mode != RunMode.EDIT || ImGui.getIO().wantTextInput || ImGui.isAnyItemActive()) return
        val control = keys.isKeyPressed(GLFW_KEY_LEFT_CONTROL) || keys.isKeyPressed(GLFW_KEY_RIGHT_CONTROL)
        val shift = keys.isKeyPressed(GLFW_KEY_LEFT_SHIFT) || keys.isKeyPressed(GLFW_KEY_RIGHT_SHIFT)
        if (control && keys.isKeyJustPressed(GLFW_KEY_S)) save()
        if (control && keys.isKeyJustPressed(GLFW_KEY_Z)) historyAction { if (shift) session.redo() else session.undo() }
        if (control && keys.isKeyJustPressed(GLFW_KEY_Y)) historyAction { session.redo() }
        if (control && keys.isKeyJustPressed(GLFW_KEY_D)) session.duplicate()
        if (keys.isKeyJustPressed(GLFW_KEY_DELETE) && (ImGui.isWindowFocused() || ImGui.isWindowHovered())) session.delete()
    }

    private fun historyAction(action: () -> Unit) {
        try {
            action()
            errorMessage = null
        } catch (
            error: Exception,
        ) {
            errorMessage = error.message ?: "Could not restore prefab history"
        }
    }

    private fun autosaveRecovery() {
        val path = recovery.autosavePath(currentPath) ?: return
        if (!dirty || session.mode != RunMode.EDIT || session.revision == lastRecoveryRevision) return
        val now = System.nanoTime()
        if (now - lastRecoveryTime < 3_000_000_000L) return
        try {
            SceneRecovery.write(path, session.snapshot())
            lastRecoveryRevision = session.revision
            lastRecoveryTime = now
        } catch (error: Exception) {
            errorMessage = "Recovery save failed: ${error.message}"
        }
    }
}
