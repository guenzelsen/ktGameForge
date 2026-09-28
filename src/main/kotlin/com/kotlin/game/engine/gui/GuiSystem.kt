package com.kotlin.game.engine.gui

import imgui.ImGui
import imgui.flag.ImGuiConfigFlags
import imgui.gl3.ImGuiImplGl3
import imgui.glfw.ImGuiImplGlfw

class GuiSystem(private val windowHandle: Long, private val editor: Boolean = true) {
    private var layoutInitialized = false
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

    fun update(deltaTime: Float, beforeNewFrame: () -> Unit = {}) {
        implGl3.newFrame()
        implGlfw.newFrame()
        beforeNewFrame()
        ImGui.newFrame()
        imgui.extension.imguizmo.ImGuizmo.beginFrame()
        if (!editor) return
        val dock = ImGui.dockSpaceOverViewport()
        if (!layoutInitialized) {
            val remaining = imgui.type.ImInt()
            val left = imgui.type.ImInt()
            val right = imgui.type.ImInt()
            val bottom = imgui.type.ImInt()
            imgui.internal.ImGui.dockBuilderRemoveNodeChildNodes(dock)
            imgui.internal.ImGui.dockBuilderSetNodeSize(dock, ImGui.getIO().displaySizeX, ImGui.getIO().displaySizeY)
            imgui.internal.ImGui.dockBuilderSplitNode(dock, imgui.flag.ImGuiDir.Left, 0.22f, left, remaining)
            imgui.internal.ImGui.dockBuilderSplitNode(remaining.get(), imgui.flag.ImGuiDir.Right, 0.27f, right, remaining)
            imgui.internal.ImGui.dockBuilderSplitNode(remaining.get(), imgui.flag.ImGuiDir.Down, 0.2f, bottom, remaining)
            imgui.internal.ImGui.dockBuilderDockWindow("Scene Hierarchy", left.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Inspector", right.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Assets", bottom.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Viewport", remaining.get())
            imgui.internal.ImGui.dockBuilderFinish(dock)
            layoutInitialized = true
        }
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