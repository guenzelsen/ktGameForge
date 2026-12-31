package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.Scene
import java.nio.file.Path

/** Replaces the running scene with another level, including the snapshot that restarting returns to. */
class LevelSwitcher(
    private val session: EditorSession,
    private val scene: Scene,
    private val assets: AssetManager,
    private val onLoaded: () -> Unit,
) {
    /**
     * Loads the scene at [path] and leaves it playing. If the scene or one of its assets cannot be loaded, the current
     * level stays as it is, including its progress.
     */
    fun load(path: Path) {
        val file = SceneFiles.read(path)
        session.replacePlaying { ScenePersistence.apply(scene, file, assets, refreshPrefabs = true) }
        onLoaded()
    }
}
