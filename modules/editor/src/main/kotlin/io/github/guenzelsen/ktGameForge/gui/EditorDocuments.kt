package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.Project
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import io.github.guenzelsen.ktGameForge.scene.SceneSettings
import java.nio.file.Path

/** Applies project and scene file actions while keeping the editable session in sync. */
class EditorDocuments(
    private val scene: Scene,
    private val assets: AssetManager,
    private val session: EditorSession,
    initialPath: Path?,
    private val onSceneReplaced: () -> Unit,
) {
    var currentPath: Path? = initialPath
        private set

    /** Creates an empty untitled scene. */
    fun newScene() {
        onSceneReplaced()
        scene.cleanup()
        scene.gameObjects.clear()
        scene.settings = SceneSettings()
        scene.skyboxRefs = null
        currentPath = null
        session.reset()
    }

    /**
     * Opens autosaved work of an untitled scene as an untitled scene with unsaved edits, so that saving it cannot
     * overwrite the scene that is open now.
     */
    fun recoverUntitled(file: SceneFile) {
        require(session.mode == RunMode.EDIT) { "Stop playing before recovering work" }
        require(!session.dirty) { "Save the open scene before recovering the untitled one" }
        // Fails before anything is replaced if the file needs assets of another project.
        ScenePersistence.apply(scene, file, assets)
        newScene()
        session.recover(file)
        onSceneReplaced()
    }

    /** Loads a scene after validation and asset preparation. */
    fun openScene(path: Path) {
        val absolute = path.toAbsolutePath().normalize()
        ScenePersistence.apply(scene, SceneFiles.read(absolute), assets, refreshPrefabs = true)
        onSceneReplaced()
        currentPath = absolute
        session.reset()
    }

    /** Saves the current scene or requires Save As for an untitled scene. */
    fun save(): Boolean {
        val path = currentPath ?: return false
        saveAs(path)
        return true
    }

    /** Atomically writes a scene, then advances its saved revision. */
    fun saveAs(path: Path) {
        val absolute = path.toAbsolutePath().normalize()
        val previous = currentPath
        SceneFiles.write(absolute, session.snapshot())
        currentPath = absolute
        session.markSaved()
        SceneRecovery.clear(absolute)
        if (previous != null && previous != absolute) SceneRecovery.clear(previous)
    }

    /** Opens or creates a project after its startup scene has been validated. */
    fun project(
        path: Path,
        create: Boolean,
    ): Project {
        val previous = assets.project
        val project = if (create) ProjectFiles.create(path) else ProjectFiles.open(path)
        val sceneFile = SceneFiles.read(project.startupScene)
        assets.project = project
        try {
            ScenePersistence.apply(scene, sceneFile, assets, refreshPrefabs = true)
        } catch (
            error: Exception,
        ) {
            assets.project = previous
            throw error
        }
        if (previous != null && previous.root != project.root) assets.releaseProject(previous, scene)
        onSceneReplaced()
        currentPath = project.startupScene
        session.reset()
        return project
    }
}
