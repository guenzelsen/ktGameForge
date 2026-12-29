package com.kotlin.game.engine.core

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.audio.api.AudioOutput
import com.kotlin.game.engine.graphics.port.GraphicsPort
import com.kotlin.game.engine.gui.EditorPreferences
import com.kotlin.game.engine.gui.EditorUi
import com.kotlin.game.engine.gui.EditorViewport
import com.kotlin.game.engine.gui.GuiSystem
import com.kotlin.game.engine.input.api.InputState
import com.kotlin.game.engine.math.Camera
import com.kotlin.game.engine.scene.Scene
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
