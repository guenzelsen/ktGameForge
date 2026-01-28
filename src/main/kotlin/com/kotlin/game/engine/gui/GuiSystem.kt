package com.kotlin.game.engine.gui

import imgui.ImGui
import imgui.flag.ImGuiConfigFlags
import imgui.gl3.ImGuiImplGl3
import imgui.glfw.ImGuiImplGlfw

class GuiSystem(private val windowHandle: Long) {
    private val implGlfw = ImGuiImplGlfw()
    private val implGl3 = ImGuiImplGl3()

    init {
        ImGui.createContext()
        val io = ImGui.getIO()

        io.addConfigFlags(ImGuiConfigFlags.NavEnableKeyboard)
        io.addConfigFlags(ImGuiConfigFlags.DockingEnable)

        ImGui.styleColorsDark()

        io.fontGlobalScale = 1.5f

        implGlfw.init(windowHandle, true)
        implGl3.init("#version 330")
    }

    // Helper: Does the UI want the keyboard? (e.g. Typing in a text box)
    fun capturesKeyboard(): Boolean {
        return ImGui.getIO().wantCaptureKeyboard
    }

    // Helper: Does the UI want the mouse? (e.g. Hovering over a window)
    fun capturesMouse(): Boolean {
        return ImGui.getIO().wantCaptureMouse
    }

    fun update(deltaTime: Float) {
        implGl3.newFrame()
        implGlfw.newFrame()
        ImGui.newFrame()
    }

    fun render() {
        ImGui.render()
        implGl3.renderDrawData(ImGui.getDrawData())
    }

    fun cleanup() {
        implGl3.shutdown()
        implGlfw.shutdown()
        ImGui.destroyContext()
    }
}