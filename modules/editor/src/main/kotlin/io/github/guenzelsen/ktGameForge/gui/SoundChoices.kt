package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.io.AudioFiles

/** A drop-down of the bundled and project sounds, shown by their names. */
class SoundChoices(
    private val assets: AssetManager,
) {
    private val bundled =
        javaClass
            .getResourceAsStream("/assets.txt")
            ?.bufferedReader()
            ?.use { it.readLines() }
            .orEmpty()
            .filter(AudioFiles::isAudio)

    /** Draws the combo and returns the selection; [none] labels the null choice. */
    fun combo(
        label: String,
        selected: String?,
        none: String,
    ): String? {
        val project =
            assets.project
                ?.let { project -> project.assets.filter { it.type == ProjectFiles.AUDIO }.associate { project.reference(it) to it.name } }
                .orEmpty()
        val choices = bundled.associateWith { it } + project
        var result = selected
        if (ImGui.beginCombo(label, selected?.let { choices[it] ?: "Missing: $it" } ?: none)) {
            if (ImGui.selectable(none, selected == null)) result = null
            for ((reference, name) in choices) {
                if (ImGui.selectable("$name##$reference", reference == selected)) result = reference
            }
            ImGui.endCombo()
        }
        return result
    }
}
