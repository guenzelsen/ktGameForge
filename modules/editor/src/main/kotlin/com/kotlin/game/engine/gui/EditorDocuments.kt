package com.kotlin.game.engine.gui

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.assets.Project
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.scene.SceneSettings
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
