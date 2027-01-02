package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui

/** Draws text that is not a constant. `ImGui.text` and `ImGui.textWrapped` would read a `%` in it as a format. */
internal object PlainText {
    /** Draws [text] as it is, wrapped only at a position set by the caller. */
    fun draw(text: String) = ImGui.textUnformatted(text)

    /** Draws [text] as it is, wrapped at the edge of the window. */
    fun drawWrapped(text: String) {
        ImGui.pushTextWrapPos()
        ImGui.textUnformatted(text)
        ImGui.popTextWrapPos()
    }
}
