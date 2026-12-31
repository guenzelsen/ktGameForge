package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui

/** Draws the settings screen. */
object SettingsMenu {
    private const val SLIDER_WIDTH = 240f
    private const val BUTTON_WIDTH = 140f
    private const val KEY_COLUMN = 170f
    private const val PERCENT = 100f

    /** Draws the menu and reports changes through [actions]. */
    fun render(
        state: SettingsMenuState,
        actions: SettingsMenuActions,
    ) = MenuPanel.draw("Settings") {
        ImGui.beginDisabled(state.locked)
        volume("Master volume", state.masterVolume, actions.setMasterVolume)
        ImGui.setItemDefaultFocus()
        volume("Effects volume", state.effectsVolume, actions.setEffectsVolume)
        volume("Music volume", state.musicVolume, actions.setMusicVolume)
        val range = state.sensitivityRange
        slider("Mouse sensitivity", state.mouseSensitivity, range.start, range.endInclusive, "%.2f", actions.setMouseSensitivity)
        if (ImGui.checkbox("Fullscreen", state.fullscreen)) actions.setFullscreen(!state.fullscreen)
        if (ImGui.checkbox("V-sync", state.vsync)) actions.setVsync(!state.vsync)
        antiAliasing(state, actions)
        ImGui.separator()
        state.bindings.forEach { row -> binding(row, state.capturing, actions) }
        if (ImGui.button("Reset key bindings")) actions.resetBindings()
        ImGui.separator()
        if (ImGui.button("Back", MenuPanel.scaled(BUTTON_WIDTH), 0f)) actions.back()
        ImGui.endDisabled()
        if (state.capturing != null) ImGui.text("Press the new key or button. Escape cancels.")
        state.notice?.let {
            ImGui.separator()
            ImGui.text(it)
        }
    }

    private fun antiAliasing(
        state: SettingsMenuState,
        actions: SettingsMenuActions,
    ) {
        ImGui.alignTextToFramePadding()
        ImGui.text("Anti-aliasing")
        for (samples in state.sampleCounts) {
            ImGui.sameLine()
            val label = if (samples == 1) "Off" else "${samples}x"
            if (ImGui.radioButton(label, samples == state.antiAliasing)) actions.setAntiAliasing(samples)
        }
    }

    private fun binding(
        row: BindingRow,
        capturing: String?,
        actions: SettingsMenuActions,
    ) {
        ImGui.alignTextToFramePadding()
        ImGui.text(row.name)
        ImGui.sameLine(MenuPanel.scaled(KEY_COLUMN))
        val label = if (capturing == row.action) "..." else row.key
        if (ImGui.button("$label###${row.action}", MenuPanel.scaled(BUTTON_WIDTH), 0f)) actions.rebind(row.action)
        row.conflict?.let {
            ImGui.sameLine()
            ImGui.text("Also used by $it")
        }
    }

    private fun volume(
        label: String,
        value: Float,
        change: (Float) -> Unit,
    ) = slider(label, value * PERCENT, 0f, PERCENT, "%.0f%%") { change(it / PERCENT) }

    private fun slider(
        label: String,
        value: Float,
        min: Float,
        max: Float,
        format: String,
        change: (Float) -> Unit,
    ) {
        val edited = floatArrayOf(value)
        ImGui.setNextItemWidth(MenuPanel.scaled(SLIDER_WIDTH))
        if (ImGui.sliderFloat(label, edited, min, max, format)) change(edited[0].coerceIn(min, max))
    }
}
