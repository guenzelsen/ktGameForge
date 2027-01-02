package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui
import imgui.flag.ImGuiWindowFlags
import io.github.guenzelsen.ktGameForge.gameplay.api.GameplayStatus

/** Draws status and controls during simulation. */
object GameplayHud {
    private const val MARGIN = 20f

    /** Widest line of control hints at a UI scale of 1; a game's own actions can make them long. */
    private const val CONTROLS_WIDTH = 560f

    /** Draws gameplay status and restart or exit controls. */
    fun render(
        status: GameplayStatus,
        gameMode: Boolean,
        controls: String,
        prompt: String?,
        notice: String?,
        restart: () -> Unit,
        exit: () -> Unit,
    ) {
        ImGui.setNextWindowPos(MARGIN, MARGIN, imgui.flag.ImGuiCond.Always)
        ImGui.setNextWindowBgAlpha(0.8f)
        ImGui.begin(
            "Gameplay",
            // Keyboard and gamepad navigation belong to the menus; during play those presses move the player.
            ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or ImGuiWindowFlags.NoMove or
                ImGuiWindowFlags.NoDocking or ImGuiWindowFlags.NoNav or ImGuiWindowFlags.NoFocusOnAppearing,
        )
        PlainText.drawWrapped(status.objective())
        notice?.let(PlainText::drawWrapped)
        prompt?.let(PlainText::draw)
        ImGui.pushTextWrapPos(MenuPanel.scaled(CONTROLS_WIDTH).coerceAtMost(ImGui.getIO().displaySizeX - 2 * MARGIN))
        PlainText.draw(controls)
        ImGui.popTextWrapPos()
        ImGui.text("Click the view to play. Escape releases the pointer.")
        if (status.checkpointSpawn != null) ImGui.text("Checkpoint reached")
        if (ImGui.button("Restart${if (status.checkpointSpawn != null) " at checkpoint" else ""}")) restart()
        if (gameMode) {
            ImGui.sameLine()
            if (ImGui.button("Exit")) exit()
        }
        ImGui.end()
    }
}
