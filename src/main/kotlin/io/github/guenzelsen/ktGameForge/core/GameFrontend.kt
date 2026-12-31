package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneRenderView

/** Runs the scene full-window with the gameplay HUD and no editor. The application's game flow owns the cursor. */
class GameFrontend(
    private val scene: Scene,
    private val assets: AssetManager,
    private val camera: Camera,
    private val graphics: GraphicsPort,
    private val gui: GuiSystem,
    private val input: InputState,
    onSceneReplaced: () -> Unit,
) : Frontend {
    override val session =
        EditorSession(scene) { file ->
            ScenePersistence.apply(scene, file, assets)
            onSceneReplaced()
        }
    override val isGame = true

    override fun start() {
        session.play()
    }

    override fun allowClose() = true

    override fun drawUi(deltaTime: Float) = Unit

    override fun drawWorld(
        width: Int,
        height: Int,
    ) {
        camera.updateProjection(width, height)
        graphics.resetStats()
        graphics.render(SceneRenderView.of(scene, assets::skybox), camera)
    }

    override fun handleCursorCapture() {
        if (input.isPrimaryMouseButtonJustPressed(gui.capturesMouse())) input.setCursorMode(true)
    }

    /** The game menus show the notice themselves. */
    override fun showSettingsNotice(message: String) = Unit

    override fun saveState() = Unit

    override fun close() = Unit
}
