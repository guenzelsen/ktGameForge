package com.kotlin.game.engine.gui

import com.kotlin.game.engine.scene.Scene
import imgui.ImGui
import imgui.flag.ImGuiWindowFlags

/** Draws status and controls during simulation. */
object GameplayHud {
    /** Draws gameplay status and restart or exit controls. */
    fun render(scene: Scene, gameMode: Boolean, restart: () -> Unit, exit: () -> Unit) {
        ImGui.setNextWindowPos(20f, 20f, imgui.flag.ImGuiCond.Always)
        ImGui.setNextWindowBgAlpha(0.8f)
        ImGui.begin("Gameplay", ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoDocking)
        ImGui.text(if (scene.completed) "Level complete!" else if (scene.plateActive) "Door open. Reach the blue exit." else "Place the crate on the green pressure plate.")
        ImGui.text("WASD move | Mouse look | Space jump | E pick up/drop | LMB throw")
        ImGui.text("Click the view to play. Escape releases the pointer.")
        if (ImGui.button("Restart")) restart()
        if (gameMode) { ImGui.sameLine(); if (ImGui.button("Exit")) exit() }
        ImGui.end()
    }
}
