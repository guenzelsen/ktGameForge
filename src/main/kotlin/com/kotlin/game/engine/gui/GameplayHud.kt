package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.Scene
import imgui.ImGui
import imgui.flag.ImGuiWindowFlags

/** Draws status and controls during simulation. */
object GameplayHud {
    /** Draws gameplay status and restart or exit controls. */
    fun render(scene: Scene, gameMode: Boolean, controls: String, prompt: String?, restart: () -> Unit, exit: () -> Unit) {
        ImGui.setNextWindowPos(20f, 20f, imgui.flag.ImGuiCond.Always)
        ImGui.setNextWindowBgAlpha(0.8f)
        ImGui.begin("Gameplay", ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoDocking)
        ImGui.textWrapped(scene.gameplay.objective(scene))
        prompt?.let(ImGui::text)
        ImGui.text(controls)
        ImGui.text("Click the view to play. Escape releases the pointer.")
        if (scene.gameplay.checkpointSpawn != null) ImGui.text("Checkpoint reached")
        if (ImGui.button("Restart${if (scene.gameplay.checkpointSpawn != null) " at checkpoint" else ""}")) restart()
        if (gameMode) { ImGui.sameLine(); if (ImGui.button("Exit")) exit() }
        ImGui.end()
    }
}
