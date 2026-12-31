package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui

/** Shared action labels and hover help for editor toolbars. */
object EditorControls {
    /** Draws a compact action with an explanation for keyboard and mouse users. */
    fun button(
        label: String,
        hint: String,
    ): Boolean {
        val clicked = ImGui.button(label)
        tooltip(hint)
        return clicked
    }

    /** Explains the previous control when the pointer rests on it. */
    fun tooltip(hint: String) {
        if (ImGui.isItemHovered()) ImGui.setTooltip(hint)
    }
}
