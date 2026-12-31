package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.gui.EditorSession

/** What differs between running the editor and running the standalone game around the same simulation. */
interface Frontend : AutoCloseable {
    /** Owns the scene's play/stop snapshots in both modes; the run state lives here. */
    val session: EditorSession

    /** True for the standalone game, where the HUD offers Exit and the world fills the window. */
    val isGame: Boolean

    /** Called once after the scene is loaded and the player is placed. */
    fun start()

    /** Whether the window may close now; the editor may defer to ask about unsaved edits. */
    fun allowClose(): Boolean

    /** Draws the frontend's own UI and, for the editor, the viewport, before the simulation advances. */
    fun drawUi(deltaTime: Float)

    /** Draws the world straight into the window; only the game does this. */
    fun drawWorld(
        width: Int,
        height: Int,
    )

    /** Captures the cursor when the player clicks the game view. */
    fun handleCursorCapture()

    /** Stores state to restore on the next launch. */
    fun saveState()

    /** Tells the user about a problem with the settings. */
    fun showSettingsNotice(message: String)
}
