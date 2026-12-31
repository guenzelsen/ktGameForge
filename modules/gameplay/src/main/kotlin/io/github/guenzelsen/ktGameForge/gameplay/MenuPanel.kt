package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui
import imgui.flag.ImGuiCond
import imgui.flag.ImGuiWindowFlags

/** The centered window that every menu screen is drawn in. */
internal object MenuPanel {
    /** Font size at a UI scale of 1, which widget widths are given for. */
    private const val BASE_FONT_SIZE = 16f
    private const val CENTER = 0.5f
    private const val BACKDROP_ALPHA = 0.88f
    private val FLAGS =
        ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoCollapse or
            ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoDocking or ImGuiWindowFlags.NoSavedSettings

    /** Converts a [width] meant for a UI scale of 1 to the current scale. The font is loaded at the scaled size. */
    fun scaled(width: Float): Float = width * ImGui.getFontSize() / BASE_FONT_SIZE

    /** Draws [content] in a window that scrolls when it is taller than the screen. */
    fun draw(
        title: String,
        content: () -> Unit,
    ) {
        val io = ImGui.getIO()
        ImGui.setNextWindowPos(io.displaySizeX * CENTER, io.displaySizeY * CENTER, ImGuiCond.Always, CENTER, CENTER)
        ImGui.setNextWindowSizeConstraints(0f, 0f, io.displaySizeX, io.displaySizeY)
        ImGui.setNextWindowBgAlpha(BACKDROP_ALPHA)
        ImGui.begin(title, FLAGS)
        content()
        ImGui.end()
    }
}
