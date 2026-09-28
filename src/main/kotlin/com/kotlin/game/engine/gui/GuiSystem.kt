package com.kotlin.game.engine.gui

import imgui.ImGui
import imgui.flag.ImGuiConfigFlags
import imgui.gl3.ImGuiImplGl3
import imgui.glfw.ImGuiImplGlfw

/** Manages the ImGui frame and input capture. */
class GuiSystem(private val windowHandle: Long, private val editor: Boolean = true) {
    private companion object {
        const val FONT_SCALE = 1.5f
        const val GLSL_VERSION = "#version 330"
        const val HIERARCHY_WIDTH = 0.22f
        const val INSPECTOR_WIDTH = 0.27f
        const val ASSETS_HEIGHT = 0.2f
    }

    private var layoutInitialized = false
    private val implGlfw = ImGuiImplGlfw()
    private val implGl3 = ImGuiImplGl3()

    init {
        ImGui.createContext()
        val io = ImGui.getIO()

        io.addConfigFlags(ImGuiConfigFlags.NavEnableKeyboard)
        io.addConfigFlags(ImGuiConfigFlags.DockingEnable)

        ImGui.styleColorsDark()

        io.fontGlobalScale = FONT_SCALE

        implGlfw.init(windowHandle, true)
        implGl3.init(GLSL_VERSION)
    }

    /** Reports whether the UI currently owns keyboard input. */
    fun capturesKeyboard(): Boolean {
        return ImGui.getIO().wantCaptureKeyboard
    }

    /** Reports whether the UI currently owns pointer input. */
    fun capturesMouse(): Boolean {
        return ImGui.getIO().wantCaptureMouse
    }

    /** Begins a new ImGui frame after updating input. */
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
            imgui.internal.ImGui.dockBuilderSplitNode(dock, imgui.flag.ImGuiDir.Left, HIERARCHY_WIDTH, left, remaining)
            imgui.internal.ImGui.dockBuilderSplitNode(remaining.get(), imgui.flag.ImGuiDir.Right, INSPECTOR_WIDTH, right, remaining)
            imgui.internal.ImGui.dockBuilderSplitNode(remaining.get(), imgui.flag.ImGuiDir.Down, ASSETS_HEIGHT, bottom, remaining)
            imgui.internal.ImGui.dockBuilderDockWindow("Scene Hierarchy", left.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Inspector", right.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Assets", bottom.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Viewport", remaining.get())
            imgui.internal.ImGui.dockBuilderFinish(dock)
            layoutInitialized = true
        }
    }

    /** Submits ImGui drawing for the current frame. */
    fun render() {
        ImGui.render()
        implGl3.renderDrawData(ImGui.getDrawData())
    }

    /** Releases resources owned by this instance. */
    fun cleanup() {
        implGl3.shutdown()
        implGlfw.shutdown()
        ImGui.destroyContext()
    }
}
