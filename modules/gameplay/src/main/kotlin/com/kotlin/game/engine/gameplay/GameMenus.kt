package com.kotlin.game.engine.gameplay

import imgui.ImGui
import imgui.flag.ImGuiCond
import imgui.flag.ImGuiWindowFlags

/** What the game menus can ask the application to do. */
class GameMenuActions(
    val start: () -> Unit,
    val resume: () -> Unit,
    val restartCheckpoint: () -> Unit,
    val restartGame: () -> Unit,
    val quit: () -> Unit,
)

/** Draws the title, pause, and completion screens as centered ImGui windows. */
object GameMenus {
    private const val BUTTON_WIDTH = 240f
    private const val CENTER = 0.5f
    private const val TITLE_TEXT = "Linked Rooms"
    private const val BACKDROP_ALPHA = 0.88f
    private val PANEL_FLAGS = ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or
        ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoDocking or ImGuiWindowFlags.NoSavedSettings

    /**
     * Draws the menu for [screen]; [controls] lists the current input bindings and [hasCheckpoint] enables the
     * checkpoint restart. Nothing is drawn while the game is playing.
     */
    fun render(screen: GameScreen, controls: String, completionText: String, hasCheckpoint: Boolean, actions: GameMenuActions) {
        when (screen) {
            GameScreen.PLAYING -> return
            GameScreen.TITLE -> panel(TITLE_TEXT) {
                ImGui.textWrapped("Solve the puzzle rooms. Throw and stack crates, climb the ramps and ride the platforms.")
                ImGui.separator()
                ImGui.textWrapped(controls)
                ImGui.separator()
                if (button("Play")) actions.start()
                if (button("Quit")) actions.quit()
            }
            GameScreen.PAUSED -> panel("Paused") {
                ImGui.textWrapped(controls)
                ImGui.separator()
                if (button("Resume")) actions.resume()
                ImGui.beginDisabled(!hasCheckpoint)
                if (button("Restart from checkpoint")) actions.restartCheckpoint()
                ImGui.endDisabled()
                if (button("Restart game")) actions.restartGame()
                if (button("Quit")) actions.quit()
            }
            GameScreen.COMPLETE -> panel("Complete") {
                ImGui.textWrapped(completionText)
                ImGui.separator()
                if (button("Play again")) actions.restartGame()
                if (button("Quit")) actions.quit()
            }
        }
    }

    private fun panel(title: String, content: () -> Unit) {
        val io = ImGui.getIO()
        ImGui.setNextWindowPos(io.displaySizeX * CENTER, io.displaySizeY * CENTER, ImGuiCond.Always, CENTER, CENTER)
        ImGui.setNextWindowBgAlpha(BACKDROP_ALPHA)
        ImGui.begin(title, PANEL_FLAGS)
        content()
        ImGui.end()
    }

    private fun button(label: String) = ImGui.button(label, BUTTON_WIDTH, 0f)
}
