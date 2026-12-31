package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.assets.Project
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name

/** Edits a project's title, gamepad support and level order. Changes go straight to project.json, outside scene undo. */
class ProjectSettingsPanel {
    private companion object {
        const val SCENE_SUFFIX = ".json"
        const val TITLE_CAPACITY = 128
    }

    private val title = ImString(TITLE_CAPACITY)
    private var titleRoot: Path? = null

    /** Draws the controls into the current window; [onError] receives a rejected change. */
    fun draw(
        project: Project,
        onError: (String) -> Unit,
    ) {
        fun change(action: () -> Unit) {
            runCatching(action).onFailure { onError(it.message ?: "Could not update the project") }
        }
        if (titleRoot != project.root) {
            titleRoot = project.root
            title.set(project.title)
        }
        ImGui.inputText("Game title", title)
        if (ImGui.isItemDeactivatedAfterEdit()) change { project.retitle(title.get()) }
        if (ImGui.checkbox("Gamepad support", project.gamepad)) change { project.enableGamepad(!project.gamepad) }
        ImGui.separator()
        ImGui.text("Levels, played from the top")
        val levels = project.levels
        levels.forEachIndexed { index, level ->
            ImGui.pushID(level)
            ImGui.text("${index + 1}. $level")
            ImGui.sameLine()
            ImGui.beginDisabled(index == 0)
            if (ImGui.button("Up")) change { project.reorderLevels(swapped(levels, index, index - 1)) }
            ImGui.endDisabled()
            ImGui.sameLine()
            ImGui.beginDisabled(index == levels.lastIndex)
            if (ImGui.button("Down")) change { project.reorderLevels(swapped(levels, index, index + 1)) }
            ImGui.endDisabled()
            ImGui.sameLine()
            ImGui.beginDisabled(levels.size == 1)
            if (ImGui.button("Remove")) change { project.reorderLevels(levels - level) }
            ImGui.endDisabled()
            ImGui.popID()
        }
        if (ImGui.beginCombo("Add level", "Choose a saved scene")) {
            val scenes =
                runCatching { scenes(project) }.getOrElse {
                    onError("Could not list the project's scenes: ${it.message}")
                    emptyList()
                }
            scenes.filterNot { it in levels }.forEach { scene ->
                if (ImGui.selectable(scene)) change { project.reorderLevels(levels + scene) }
            }
            ImGui.endCombo()
        }
    }

    private fun swapped(
        levels: List<String>,
        first: Int,
        second: Int,
    ) = levels.toMutableList().also {
        it[first] = levels[second]
        it[second] = levels[first]
    }

    /** Scene documents saved directly in the project's scenes folder. */
    private fun scenes(project: Project): List<String> {
        val directory = project.root.resolve(ProjectFiles.SCENES_DIRECTORY)
        if (!Files.isDirectory(directory)) return emptyList()
        return Files.list(directory).use { paths ->
            paths
                .map { it.name }
                .filter { it.endsWith(SCENE_SUFFIX) }
                .map { "${ProjectFiles.SCENES_DIRECTORY}/$it" }
                .sorted()
                .toList()
        }
    }
}
