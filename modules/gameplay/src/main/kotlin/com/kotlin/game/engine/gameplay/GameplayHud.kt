package com.kotlin.game.engine.gameplay

import com.kotlin.game.engine.gameplay.api.GameplayStatus
import imgui.ImGui
import imgui.flag.ImGuiWindowFlags

/** Draws status and controls during simulation. */
object GameplayHud {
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
        ImGui.setNextWindowPos(20f, 20f, imgui.flag.ImGuiCond.Always)
        ImGui.setNextWindowBgAlpha(0.8f)
        ImGui.begin(
            "Gameplay",
            // Keyboard and gamepad navigation belong to the menus; during play those presses move the player.
            ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or ImGuiWindowFlags.NoMove or
                ImGuiWindowFlags.NoDocking or ImGuiWindowFlags.NoNav or ImGuiWindowFlags.NoFocusOnAppearing,
        )
        ImGui.textWrapped(status.objective())
        notice?.let(ImGui::textWrapped)
        prompt?.let(ImGui::text)
        ImGui.text(controls)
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
