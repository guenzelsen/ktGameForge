package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.gui.EditorPreferences
import io.github.guenzelsen.ktGameForge.gui.EditorUi
import io.github.guenzelsen.ktGameForge.gui.EditorViewport
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.scene.Scene
import java.nio.file.Path

/** Shows the editor panels and renders the scene into the editor viewport. */
class EditorFrontend(
    scene: Scene,
    assets: AssetManager,
    scenePath: Path?,
    private val preferences: EditorPreferences,
    private val gameCamera: Camera,
    graphics: GraphicsPort,
    gui: GuiSystem,
    input: InputState,
    private val persistState: Boolean,
    onSceneReplaced: () -> Unit,
    requestWindowClose: () -> Unit,
    private val resetPlayer: () -> Unit,
    audio: AudioOutput,
) : Frontend {
    private val ui = EditorUi(scene, assets, scenePath, onSceneReplaced, input, preferences, requestWindowClose, gui, audio)
    override val session = ui.session

    /** The viewport that the editor draws the scene into. */
    val viewport =
        EditorViewport(session, input, graphics, assets, gui).also { view ->
            preferences.data.cameraPosition
                .takeIf { it.size == 3 }
                ?.let { view.camera.position.set(it[0], it[1], it[2]) }
            preferences.data.cameraRotation
                .takeIf { it.size == 3 }
                ?.let { view.camera.rotation.set(it[0], it[1], it[2]) }
        }
    override val isGame = false

    /** Whether the editor closes to show the project overview. */
    val overviewRequested: Boolean get() = ui.overviewRequested

    override fun start() = Unit

    override fun allowClose() = !ui.requestClose()

    override fun drawUi(deltaTime: Float) {
        ui.render()
        viewport.render(gameCamera, deltaTime, resetPlayer)
    }

    override fun drawWorld(
        width: Int,
        height: Int,
    ) = Unit

    override fun handleCursorCapture() = Unit

    override fun showSettingsNotice(message: String) = ui.warn(message)

    override fun saveState() {
        if (!persistState) return
        val _ = runCatching { preferences.save(viewport.camera.position, viewport.camera.rotation) }
    }

    override fun close() = viewport.close()
}
