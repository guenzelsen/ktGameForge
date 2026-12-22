package com.kotlin.game.engine.gameplay

import imgui.ImGui
import imgui.flag.ImGuiCond
import imgui.flag.ImGuiWindowFlags

/** Draws the title, pause, and completion screens as centered ImGui windows. */
object GameMenus {
    private const val BUTTON_WIDTH = 240f
    private const val CENTER = 0.5f
    private const val BACKDROP_ALPHA = 0.88f
    private val PANEL_FLAGS =
        ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or
            ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoDocking or ImGuiWindowFlags.NoSavedSettings

    /** Draws the menu for the current screen. Nothing is drawn while the game is playing. */
    fun render(
        state: GameMenuState,
        actions: GameMenuActions,
    ) {
        when (state.screen) {
            GameScreen.PLAYING -> return
            GameScreen.TITLE -> panel(state.title) { title(state, actions) }
            GameScreen.PAUSED -> panel("Paused") { paused(state, actions) }
            GameScreen.LEVEL_COMPLETE ->
                panel("Level complete") {
                    ImGui.textWrapped(state.completionText)
                    notice(state)
                    ImGui.separator()
                    if (button("Next level")) actions.nextLevel()
                    if (button("Quit")) actions.quit()
                }
            GameScreen.CONFIRM_NEW_GAME ->
                panel("New game") {
                    ImGui.textWrapped("Starting a new game replaces your saved progress.")
                    notice(state)
                    ImGui.separator()
                    if (button("Start new game")) actions.confirmNewGame()
                    if (button("Cancel")) actions.cancelNewGame()
                }
            GameScreen.COMPLETE ->
                panel("Complete") {
                    ImGui.textWrapped(state.completionText)
                    notice(state)
                    ImGui.separator()
                    if (button("New game")) actions.newGame()
                    if (button("Quit")) actions.quit()
                }
        }
    }

    private fun title(
        state: GameMenuState,
        actions: GameMenuActions,
    ) {
        ImGui.textWrapped("Solve the puzzle rooms. Throw and stack crates, climb the ramps and ride the platforms.")
        ImGui.separator()
        ImGui.textWrapped(state.controls)
        notice(state)
        ImGui.separator()
        if (state.hasSave) {
            if (button("Continue")) actions.continueGame()
            if (button("New game")) actions.newGame()
        } else if (button("Play")) {
            actions.newGame()
        }
        if (button("Quit")) actions.quit()
    }

    private fun paused(
        state: GameMenuState,
        actions: GameMenuActions,
    ) {
        ImGui.textWrapped(state.controls)
        notice(state)
        ImGui.separator()
        if (button("Resume")) actions.resume()
        ImGui.beginDisabled(!state.hasCheckpoint)
        if (button("Restart from checkpoint")) actions.restartCheckpoint()
        ImGui.endDisabled()
        if (button("Restart level")) actions.restartLevel()
        if (button("New game")) actions.newGame()
        if (button("Quit")) actions.quit()
    }

    private fun notice(state: GameMenuState) {
        state.notice?.let {
            ImGui.separator()
            ImGui.textWrapped(it)
        }
    }

    private fun panel(
        title: String,
        content: () -> Unit,
    ) {
        val io = ImGui.getIO()
        ImGui.setNextWindowPos(io.displaySizeX * CENTER, io.displaySizeY * CENTER, ImGuiCond.Always, CENTER, CENTER)
        ImGui.setNextWindowBgAlpha(BACKDROP_ALPHA)
        ImGui.begin(title, PANEL_FLAGS)
        content()
        ImGui.end()
    }

    private fun button(label: String) = ImGui.button(label, BUTTON_WIDTH, 0f)
}
