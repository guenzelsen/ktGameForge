package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.flag.ImGuiCol
import imgui.flag.ImGuiCond
import imgui.flag.ImGuiKey
import imgui.flag.ImGuiSelectableFlags
import imgui.flag.ImGuiStyleVar
import imgui.flag.ImGuiWindowFlags
import imgui.type.ImBoolean
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.assets.ProjectFolders
import io.github.guenzelsen.ktGameForge.assets.ProjectTemplate
import java.nio.file.Path

/** Draws the list of game projects that the editor starts with, and its dialogs. */
class ProjectOverviewPanel(
    private val uiScale: Float,
    defaultParent: Path,
) {
    private companion object {
        const val CREATE_DIALOG = "New project"
        const val ADD_DIALOG = "Add existing project"
        const val SCAN_DIALOG = "Scan folder"
        const val TITLE_CAPACITY = 128
        const val PATH_CAPACITY = 512
        const val HEADING_SCALE = 1.5f
        const val MARGIN = 24f
        const val SIDEBAR_WIDTH = 190f
        const val FIELD_WIDTH = 460f
        const val ROW_PADDING = 8f
        const val PROBLEM_HEIGHT = 190f
        const val STATUS_LINES = 2
        const val CENTER = 0.5f
        const val FILL = -1f
        const val CODE_TAG = "Kotlin"
        const val WINDOW_FLAGS =
            ImGuiWindowFlags.NoDecoration or ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoDocking or
                ImGuiWindowFlags.NoSavedSettings or ImGuiWindowFlags.NoBringToFrontOnFocus
        const val DIALOG_FLAGS = ImGuiWindowFlags.AlwaysAutoResize or ImGuiWindowFlags.NoSavedSettings

        /** The editor's notice colours. */
        val PROBLEM_COLOR = floatArrayOf(1f, 0.46f, 0.42f, 1f)
        val SUCCESS_COLOR = floatArrayOf(0.48f, 0.82f, 0.63f, 1f)

        /** Muted, but readable on a selected row too. */
        val PATH_COLOR = floatArrayOf(0.66f, 0.70f, 0.74f, 1f)
        val TAG_COLOR = floatArrayOf(0.45f, 0.77f, 0.88f, 1f)
    }

    private val title = ImString(TITLE_CAPACITY)
    private val parent = ImString(defaultParent.toString(), PATH_CAPACITY)
    private val existing = ImString(PATH_CAPACITY)
    private val scanned = ImString(defaultParent.toString(), PATH_CAPACITY)
    private val withCode = ImBoolean(false)
    private var template = ProjectTemplate.EMPTY
    private var selected: Path? = null

    /** Whether Enter went down inside the open dialog. */
    private var enterHeld = false

    /** Draws the overview over the whole window. */
    fun draw(
        state: ProjectOverviewState,
        actions: ProjectOverviewActions,
    ) {
        val io = ImGui.getIO()
        ImGui.setNextWindowPos(0f, 0f)
        ImGui.setNextWindowSize(io.displaySizeX, io.displaySizeY)
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, MARGIN * uiScale, MARGIN * uiScale)
        ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, 0f)
        ImGui.begin("Project overview", WINDOW_FLAGS)
        ImGui.popStyleVar(2)
        ImGui.setWindowFontScale(HEADING_SCALE)
        ImGui.text("Projects")
        ImGui.setWindowFontScale(1f)
        drawToolbar(state, actions)
        ImGui.spacing()
        val footer =
            if (state.problem != null) {
                PROBLEM_HEIGHT * uiScale
            } else {
                ImGui.getFrameHeightWithSpacing() * STATUS_LINES
            }
        val listWidth = ImGui.getContentRegionAvailX() - SIDEBAR_WIDTH * uiScale
        ImGui.beginChild("Project list", listWidth, -footer, true)
        if (state.projects.isEmpty()) drawEmptyHint()
        state.projects.forEach { drawRow(it, state, actions) }
        ImGui.endChild()
        ImGui.sameLine()
        ImGui.beginChild("Project actions", 0f, -footer, false, ImGuiWindowFlags.NoBackground)
        drawSidebar(state, actions)
        ImGui.endChild()
        drawFooter(state, actions)
        ImGui.end()
    }

    private fun drawToolbar(
        state: ProjectOverviewState,
        actions: ProjectOverviewActions,
    ) {
        ImGui.beginDisabled(state.activity != null)
        if (ImGui.button("+ New project")) ImGui.openPopup(CREATE_DIALOG)
        ImGui.sameLine()
        if (EditorControls.button("Add existing", "Add a project folder to the list")) ImGui.openPopup(ADD_DIALOG)
        ImGui.sameLine()
        if (EditorControls.button("Scan folder", "Add every project found in a folder")) ImGui.openPopup(SCAN_DIALOG)
        ImGui.endDisabled()
        dialog(CREATE_DIALOG) { drawCreateDialog(state, actions) }
        dialog(ADD_DIALOG) {
            pathDialog("Project folder", "Add", existing) { actions.addExisting(it) }
        }
        dialog(SCAN_DIALOG) {
            pathDialog("Folder to search", "Scan", scanned) { actions.scan(it) }
        }
    }

    private fun drawEmptyHint() {
        ImGui.textWrapped("No projects yet.")
        ImGui.textDisabled("Create one with New project, or list the ones you have with Add existing or Scan folder.")
    }

    /** A selectable row with the title above the path, or above the problem. */
    private fun drawRow(
        project: ProjectSummary,
        state: ProjectOverviewState,
        actions: ProjectOverviewActions,
    ) {
        val padding = ROW_PADDING * uiScale
        val lineHeight = ImGui.getTextLineHeightWithSpacing()
        ImGui.pushID(project.root.toString())
        val startX = ImGui.getCursorPosX()
        val startY = ImGui.getCursorPosY()
        val height = lineHeight + ImGui.getTextLineHeight() + padding * 2
        if (ImGui.selectable("##project", selected == project.root, ImGuiSelectableFlags.AllowDoubleClick, 0f, height)) {
            selected = project.root
            val confirmed = ImGui.isMouseDoubleClicked(0) || ImGui.isKeyPressed(ImGuiKey.Enter)
            if (confirmed && project.problem == null && state.activity == null) actions.open(project)
        }
        val endY = ImGui.getCursorPosY()
        ImGui.setCursorPos(startX + padding, startY + padding)
        ImGui.textUnformatted(project.title)
        if (project.repository != null) {
            ImGui.sameLine()
            colored(TAG_COLOR, CODE_TAG)
        }
        ImGui.setCursorPos(startX + padding, startY + padding + lineHeight)
        colored(PATH_COLOR, project.root.toString())
        project.problem?.let {
            ImGui.sameLine()
            colored(PROBLEM_COLOR, it)
        }
        ImGui.setCursorPos(startX, endY)
        // Tells ImGui that the row ends here although the cursor was moved by hand.
        ImGui.dummy(0f, 0f)
        ImGui.popID()
    }

    private fun drawSidebar(
        state: ProjectOverviewState,
        actions: ProjectOverviewActions,
    ) {
        val project = state.projects.firstOrNull { it.root == selected }
        ImGui.beginDisabled(project == null || project.problem != null || state.activity != null)
        if (ImGui.button("Open", FILL, 0f)) project?.let(actions.open)
        if (ImGui.button("Play", FILL, 0f)) project?.let(actions.play)
        ImGui.endDisabled()
        ImGui.beginDisabled(project == null || state.activity != null)
        if (ImGui.button("Remove from list", FILL, 0f)) project?.let(actions.remove)
        EditorControls.tooltip("The project's files stay where they are")
        ImGui.endDisabled()
    }

    private fun drawFooter(
        state: ProjectOverviewState,
        actions: ProjectOverviewActions,
    ) {
        val problem = state.problem
        if (problem != null) {
            ImGui.beginChild("Problem", 0f, -ImGui.getFrameHeightWithSpacing(), true)
            ImGui.pushTextWrapPos()
            colored(PROBLEM_COLOR, problem)
            ImGui.popTextWrapPos()
            ImGui.endChild()
            if (ImGui.button("Dismiss")) actions.dismissProblem()
            return
        }
        val activity = state.activity
        if (activity == null) {
            state.notice?.let { colored(SUCCESS_COLOR, it) }
            return
        }
        ImGui.alignTextToFramePadding()
        ImGui.textUnformatted(activity)
        if (state.cancellable) {
            ImGui.sameLine()
            if (ImGui.button("Stop")) actions.cancelActivity()
        }
        state.activityDetail?.let {
            ImGui.pushStyleColor(ImGuiCol.Text, ImGui.getColorU32(ImGuiCol.TextDisabled))
            ImGui.textUnformatted(it)
            ImGui.popStyleColor()
        }
    }

    private fun dialog(
        name: String,
        content: () -> Unit,
    ) {
        val io = ImGui.getIO()
        ImGui.setNextWindowPos(io.displaySizeX * CENTER, io.displaySizeY * CENTER, ImGuiCond.Appearing, CENTER, CENTER)
        if (!ImGui.beginPopupModal(name, DIALOG_FLAGS)) return
        content()
        ImGui.endPopup()
    }

    private fun drawCreateDialog(
        state: ProjectOverviewState,
        actions: ProjectOverviewActions,
    ) {
        if (ImGui.isWindowAppearing()) ImGui.setKeyboardFocusHere()
        field("Name", title)
        field("Create in", parent)
        ImGui.beginDisabled(!state.canCreateCode)
        ImGui.checkbox("With Kotlin code", withCode)
        ImGui.endDisabled()
        ImGui.textDisabled(
            if (state.canCreateCode) {
                "Adds a Gradle build for your own behaviors and systems."
            } else {
                "Needs the engine's source checkout, which was not found."
            },
        )
        drawTemplateChoice(state.canCreateCode && withCode.get())
        val folder = ProjectFolders.folderName(title.get())
        val target = runCatching { ProjectFolders.path(parent.get()).resolve(folder) }.getOrNull()
        ImGui.pushTextWrapPos(ImGui.getCursorPosX() + FIELD_WIDTH * uiScale)
        ImGui.textUnformatted(if (folder.isEmpty() || target == null) " " else "Folder: $target")
        ImGui.popTextWrapPos()
        confirm("Create and open", folder.isNotEmpty() && target != null) {
            actions.create(title.get(), parent.get(), state.canCreateCode && withCode.get(), template)
            title.set("")
        }
    }

    private fun drawTemplateChoice(code: Boolean) {
        ImGui.text("Start with")
        ImGui.setNextItemWidth(FIELD_WIDTH * uiScale)
        if (ImGui.beginCombo("##template", template.label)) {
            ProjectTemplate.entries.forEach { if (ImGui.selectable(it.label, it == template)) template = it }
            ImGui.endCombo()
        }
        ImGui.textDisabled(
            when {
                template == ProjectTemplate.EMPTY -> "Nothing in it yet."
                code -> "A floor, a light and a spinning cube, with its example code."
                else -> "A floor, a light and a cube."
            },
        )
    }

    private fun pathDialog(
        label: String,
        action: String,
        path: ImString,
        onConfirm: (String) -> Unit,
    ) {
        if (ImGui.isWindowAppearing()) ImGui.setKeyboardFocusHere()
        field(label, path)
        confirm(action, path.get().isNotBlank()) { onConfirm(path.get()) }
    }

    private fun field(
        label: String,
        value: ImString,
    ) {
        ImGui.text(label)
        ImGui.setNextItemWidth(FIELD_WIDTH * uiScale)
        ImGui.inputText("##$label", value)
    }

    /**
     * Draws the closing buttons; Enter confirms and Escape cancels. Enter counts when it is released, because closing the
     * dialog while the key is down would press the toolbar button that opened it.
     */
    private fun confirm(
        action: String,
        enabled: Boolean,
        onConfirm: () -> Unit,
    ) {
        if (ImGui.isWindowAppearing()) {
            enterHeld = false
        } else if (ImGui.isKeyPressed(ImGuiKey.Enter, false)) {
            // With keyboard navigation, or in an open combo box, Enter belongs to the highlighted widget.
            val io = ImGui.getIO()
            enterHeld = io.wantTextInput || (!io.navVisible && ImGui.isWindowFocused())
        }
        ImGui.beginDisabled(!enabled)
        val confirmed = ImGui.button(action) || (enabled && enterHeld && ImGui.isKeyReleased(ImGuiKey.Enter))
        ImGui.endDisabled()
        ImGui.sameLine()
        val cancelled = ImGui.button("Cancel") || ImGui.isKeyPressed(ImGuiKey.Escape, false)
        if (cancelled) {
            ImGui.closeCurrentPopup()
        } else if (confirmed) {
            ImGui.closeCurrentPopup()
            onConfirm()
        }
    }

    /** Draws [text] as it is; `ImGui.textColored` would read a `%` in it as a format. */
    private fun colored(
        color: FloatArray,
        text: String,
    ) {
        ImGui.pushStyleColor(ImGuiCol.Text, color[0], color[1], color[2], color[3])
        ImGui.textUnformatted(text)
        ImGui.popStyleColor()
    }
}
