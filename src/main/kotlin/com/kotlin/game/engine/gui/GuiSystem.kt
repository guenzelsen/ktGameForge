package com.kotlin.game.engine.gui

import com.kotlin.game.engine.core.port.ViewportSurface
import imgui.ImGui
import imgui.flag.ImGuiConfigFlags
import java.nio.file.Files
import java.nio.file.Path

/** Manages the ImGui frame and input capture. */
class GuiSystem(private val backend: GuiBackend, private val editor: Boolean = true) : AutoCloseable {
    private companion object {
        const val FONT_SCALE = 1.5f
        const val HIERARCHY_WIDTH = 0.22f
        const val INSPECTOR_WIDTH = 0.27f
        const val ASSETS_HEIGHT = 0.2f
    }

    private var layoutInitialized = false

    init {
        ImGui.createContext()
        val io = ImGui.getIO()

        io.addConfigFlags(ImGuiConfigFlags.NavEnableKeyboard)
        io.addConfigFlags(ImGuiConfigFlags.DockingEnable)

        ImGui.styleColorsDark()

        io.fontGlobalScale = FONT_SCALE

        backend.initialize()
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
        backend.beginFrame()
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
        backend.render()
    }

    /** Displays a backend viewport surface in the active ImGui panel. */
    fun image(surface: ViewportSurface, width: Float, height: Float) = backend.image(surface, width, height)

    /** Releases resources owned by this instance. */
    override fun close() {
        backend.close()
        ImGui.destroyContext()
    }

    /** Loads a user-specific layout without rebuilding the default dock tree. */
    fun useLayout(path: Path) {
        Files.createDirectories(path.parent)
        ImGui.getIO().setIniFilename(path.toString())
        if (Files.exists(path)) {
            ImGui.loadIniSettingsFromDisk(path.toString())
            layoutInitialized = true
        }
    }

    /** Disables saved UI layout for deterministic smoke runs. */
    fun disableIniPersistence() { ImGui.getIO().setIniFilename(null) }

    /** Current framebuffer width, including display scaling. */
    fun framebufferWidth(): Int = (ImGui.getIO().displaySizeX * ImGui.getIO().displayFramebufferScaleX).toInt()

    /** Current framebuffer height, including display scaling. */
    fun framebufferHeight(): Int = (ImGui.getIO().displaySizeY * ImGui.getIO().displayFramebufferScaleY).toInt()

    /** Shows a simple diagnostic panel during a frame. */
    fun showError(title: String, message: String) {
        ImGui.begin(title)
        ImGui.textWrapped(message)
        ImGui.end()
    }
}
