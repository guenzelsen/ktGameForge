package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui
import imgui.flag.ImGuiKey

/** Draws the title, pause, and completion screens as centered ImGui windows. */
object GameMenus {
    private const val BUTTON_WIDTH = 240f

    /** Draws the menu for the current screen. Nothing is drawn while the game is playing. */
    fun render(
        state: GameMenuState,
        actions: GameMenuActions,
    ) {
        when (state.screen) {
            GameScreen.PLAYING, GameScreen.SETTINGS -> return
            GameScreen.TITLE -> panel(state.title) { title(state, actions) }
            GameScreen.PAUSED -> panel("Paused") { paused(state, actions) }
            GameScreen.LEVEL_COMPLETE ->
                panel("Level complete") {
                    PlainText.drawWrapped(state.completionText)
                    notice(state)
                    ImGui.separator()
                    if (defaultButton("Next level")) actions.nextLevel()
                    if (button("Quit")) actions.quit()
                }
            GameScreen.CONFIRM_NEW_GAME ->
                panel("New game") {
                    ImGui.textWrapped("Starting a new game replaces your saved progress.")
                    notice(state)
                    ImGui.separator()
                    if (button("Start new game")) actions.confirmNewGame()
                    if (defaultButton("Cancel")) actions.cancelNewGame()
                }
            GameScreen.COMPLETE ->
                panel("Complete") {
                    PlainText.drawWrapped(state.completionText)
                    notice(state)
                    ImGui.separator()
                    if (defaultButton("New game")) actions.newGame()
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
        PlainText.drawWrapped(state.controls)
        notice(state)
        ImGui.separator()
        if (state.hasSave) {
            if (defaultButton("Continue")) actions.continueGame()
            if (button("New game")) actions.newGame()
        } else if (defaultButton("Play")) {
            actions.newGame()
        }
        if (button("Settings")) actions.openSettings()
        if (button("Quit")) actions.quit()
    }

    private fun paused(
        state: GameMenuState,
        actions: GameMenuActions,
    ) {
        PlainText.drawWrapped(state.controls)
        notice(state)
        ImGui.separator()
        if (defaultButton("Resume")) actions.resume()
        ImGui.beginDisabled(!state.hasCheckpoint)
        if (button("Restart from checkpoint")) actions.restartCheckpoint()
        ImGui.endDisabled()
        if (button("Restart level")) actions.restartLevel()
        if (button("New game")) actions.newGame()
        if (button("Settings")) actions.openSettings()
        if (button("Quit")) actions.quit()
    }

    private fun notice(state: GameMenuState) {
        state.notice?.let {
            ImGui.separator()
            PlainText.drawWrapped(it)
        }
    }

    private fun panel(
        title: String,
        content: () -> Unit,
    ) = MenuPanel.draw(title, content)

    private fun button(label: String) = ImGui.button(label, MenuPanel.scaled(BUTTON_WIDTH), 0f)

    /**
     * The button that keyboard and gamepad navigation starts on. ImGui ignores A while no highlight shows, which is the
     * case before the first D-pad or stick move, so A then presses this button.
     */
    private fun defaultButton(label: String): Boolean {
        val pressed = button(label)
        ImGui.setItemDefaultFocus()
        return pressed || (!ImGui.getIO().navVisible && ImGui.isKeyPressed(ImGuiKey.GamepadFaceDown, false))
    }
}
