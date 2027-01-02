package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.flag.ImGuiBackendFlags
import imgui.flag.ImGuiCol
import imgui.flag.ImGuiConfigFlags
import imgui.flag.ImGuiKey
import io.github.guenzelsen.ktGameForge.graphics.port.GuiBackend
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputState
import java.nio.file.Files
import java.nio.file.Path

/**
 * Manages the ImGui frame and input capture.
 *
 * @property dockSpace whether the editor's dock space fills the window, from the next frame on.
 */
class GuiSystem(
    private val backend: GuiBackend,
    var dockSpace: Boolean = true,
    val uiScale: Float = 1f,
) : AutoCloseable {
    private companion object {
        const val FONT_SIZE = 16f
        const val MIN_UI_SCALE = 0.75f
        const val MAX_UI_SCALE = 2f
        const val HIERARCHY_WIDTH = 0.23f
        const val INSPECTOR_WIDTH = 0.28f
        const val ASSETS_HEIGHT = 0.24f
        const val STICK_NAVIGATION = 0.5f
        val NAVIGATION_BUTTONS =
            mapOf(
                GamepadButton.A to ImGuiKey.GamepadFaceDown,
                GamepadButton.B to ImGuiKey.GamepadFaceRight,
            )
    }

    private var layoutInitialized = false
    private var selectDefaultTabs = false
    private var loadedLayout: Path? = null

    init {
        require(uiScale in MIN_UI_SCALE..MAX_UI_SCALE) { "UI scale must be between $MIN_UI_SCALE and $MAX_UI_SCALE" }
        val font =
            checkNotNull(SystemFont.find()) {
                "No TrueType font found. Install Noto Sans, DejaVu Sans or Liberation Sans."
            }
        ImGui.createContext()
        val io = ImGui.getIO()

        io.addConfigFlags(ImGuiConfigFlags.DockingEnable)

        ImGui.styleColorsDark()
        io.fonts.addFontFromFileTTF(font.toString(), FONT_SIZE * uiScale)
        val style = ImGui.getStyle()
        style.setWindowPadding(10f, 9f)
        style.setFramePadding(9f, 5f)
        style.setItemSpacing(8f, 7f)
        style.setItemInnerSpacing(6f, 5f)
        style.setFrameRounding(4f)
        style.setTabRounding(4f)
        style.setGrabRounding(3f)
        style.setWindowRounding(4f)
        style.setColor(ImGuiCol.WindowBg, 0.105f, 0.12f, 0.15f, 1f)
        style.setColor(ImGuiCol.ChildBg, 0.13f, 0.15f, 0.18f, 1f)
        style.setColor(ImGuiCol.FrameBg, 0.18f, 0.21f, 0.25f, 1f)
        style.setColor(ImGuiCol.Button, 0.20f, 0.26f, 0.32f, 1f)
        style.setColor(ImGuiCol.ButtonHovered, 0.27f, 0.38f, 0.46f, 1f)
        style.setColor(ImGuiCol.Header, 0.20f, 0.31f, 0.39f, 1f)
        style.setColor(ImGuiCol.HeaderHovered, 0.27f, 0.40f, 0.49f, 1f)
        style.setColor(ImGuiCol.TabActive, 0.20f, 0.35f, 0.44f, 1f)
        style.setColor(ImGuiCol.CheckMark, 0.45f, 0.77f, 0.88f, 1f)
        style.setColor(ImGuiCol.PopupBg, 0.13f, 0.15f, 0.18f, 1f)
        style.setColor(ImGuiCol.TitleBgActive, 0.20f, 0.31f, 0.39f, 1f)
        style.setColor(ImGuiCol.ModalWindowDimBg, 0f, 0f, 0f, 0.55f)
        style.scaleAllSizes(uiScale)

        backend.initialize()
    }

    /** Lets a gamepad move through and activate widgets, from the next frame on. */
    var gamepadNavigation = false

    /**
     * Lets the keyboard move through and activate widgets, from the next frame on. Turn it off while the keys belong to
     * the game, or an arrow key and Space would press the editor's buttons.
     */
    var keyboardNavigation = true

    /**
     * Forwards the gamepad to ImGui; call before the new frame starts. ImGui's GLFW backend must not do this: imgui-java
     * 1.90.0 frees memory there that the JVM owns, which crashes the process. Buttons are forwarded even while
     * navigation is off, so one held while a menu opens does not count as a new press. The left stick acts as the D-pad,
     * because ImGui itself only scrolls with it.
     */
    fun feedGamepad(input: InputState) {
        val io = ImGui.getIO()
        if (input.gamepadConnected) {
            io.addBackendFlags(ImGuiBackendFlags.HasGamepad)
        } else {
            io.removeBackendFlags(ImGuiBackendFlags.HasGamepad)
        }
        NAVIGATION_BUTTONS.forEach { (button, key) -> io.addKeyEvent(key, input.isGamepadPressed(button)) }
        val sticks = input.gamepadSticks

        fun direction(
            key: Int,
            button: GamepadButton,
            stick: Float,
        ) = io.addKeyEvent(key, input.isGamepadPressed(button) || stick > STICK_NAVIGATION)
        direction(ImGuiKey.GamepadDpadLeft, GamepadButton.DPAD_LEFT, -sticks.leftX)
        direction(ImGuiKey.GamepadDpadRight, GamepadButton.DPAD_RIGHT, sticks.leftX)
        direction(ImGuiKey.GamepadDpadUp, GamepadButton.DPAD_UP, -sticks.leftY)
        direction(ImGuiKey.GamepadDpadDown, GamepadButton.DPAD_DOWN, sticks.leftY)
    }

    /** Reports whether the UI currently owns keyboard input. */
    fun capturesKeyboard(): Boolean = ImGui.getIO().wantCaptureKeyboard

    /** Reports whether the UI currently owns pointer input. */
    fun capturesMouse(): Boolean = ImGui.getIO().wantCaptureMouse

    /** Begins a new ImGui frame after updating input. */
    fun update(
        deltaTime: Float,
        beforeNewFrame: () -> Unit = {},
    ) {
        // The platform backend polls gamepads itself while this flag is set, so it is only set after the backend ran.
        ImGui.getIO().removeConfigFlags(ImGuiConfigFlags.NavEnableGamepad)
        backend.beginFrame()
        if (gamepadNavigation) ImGui.getIO().addConfigFlags(ImGuiConfigFlags.NavEnableGamepad)
        if (keyboardNavigation) {
            ImGui.getIO().addConfigFlags(ImGuiConfigFlags.NavEnableKeyboard)
        } else {
            ImGui.getIO().removeConfigFlags(ImGuiConfigFlags.NavEnableKeyboard)
        }
        beforeNewFrame()
        ImGui.newFrame()
        imgui.extension.imguizmo.ImGuizmo
            .beginFrame()
        if (!dockSpace) return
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
            val bottomHeight = if (uiScale >= 1.75f && ImGui.getIO().displaySizeY < 800f) 0.17f else ASSETS_HEIGHT
            imgui.internal.ImGui.dockBuilderSplitNode(remaining.get(), imgui.flag.ImGuiDir.Down, bottomHeight, bottom, remaining)
            imgui.internal.ImGui.dockBuilderDockWindow("Scene Hierarchy", left.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Inspector", right.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Console", bottom.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Diagnostics", bottom.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Assets", bottom.get())
            imgui.internal.ImGui.dockBuilderDockWindow("Viewport", remaining.get())
            imgui.internal.ImGui.dockBuilderFinish(dock)
            layoutInitialized = true
            selectDefaultTabs = true
        }
    }

    /** Submits ImGui drawing for the current frame. */
    fun render() {
        if (selectDefaultTabs) {
            ImGui.setWindowFocus("Assets")
            selectDefaultTabs = false
        }
        ImGui.render()
        backend.render()
    }

    /** Displays a backend viewport surface in the active ImGui panel. */
    fun image(
        surface: ViewportSurface,
        width: Float,
        height: Float,
    ) = backend.image(surface, width, height)

    /** Displays a backend texture in the active ImGui panel. */
    fun image(
        texture: TextureResource,
        width: Float,
        height: Float,
    ) = backend.image(texture, width, height)

    /** Releases resources owned by this instance. */
    override fun close() {
        backend.close()
        ImGui.destroyContext()
    }

    /** Loads a user-specific layout without rebuilding the default dock tree, and saves later changes to it. */
    fun useLayout(path: Path) {
        Files.createDirectories(path.parent)
        ImGui.getIO().iniFilename = path.toString()
        // After a visit to the project overview the layout is still in memory, except for the selected tabs.
        if (loadedLayout == path) {
            selectDefaultTabs = true
            return
        }
        loadedLayout = path
        if (Files.exists(path)) {
            ImGui.loadIniSettingsFromDisk(path.toString())
            layoutInitialized = true
        }
    }

    /** Saves the layout in use and stops saving, until [useLayout] is called again. */
    fun detachLayout() {
        if (loadedLayout != null) ImGui.getIO().iniFilename?.let(ImGui::saveIniSettingsToDisk)
        disableIniPersistence()
    }

    /** Disables saved UI layout for deterministic smoke runs. */
    fun disableIniPersistence() {
        ImGui.getIO().setIniFilename(null)
    }

    /** Rebuilds the default workspace and replaces the saved layout. */
    fun resetLayout() {
        val path = ImGui.getIO().iniFilename
        if (path != null) Files.deleteIfExists(Path.of(path))
        layoutInitialized = false
    }

    /** Current framebuffer width, including display scaling. */
    fun framebufferWidth(): Int = (ImGui.getIO().displaySizeX * ImGui.getIO().displayFramebufferScaleX).toInt()

    /** Current framebuffer height, including display scaling. */
    fun framebufferHeight(): Int = (ImGui.getIO().displaySizeY * ImGui.getIO().displayFramebufferScaleY).toInt()

    /** Shows a simple diagnostic panel during a frame. */
    fun showError(
        title: String,
        message: String,
    ) {
        ImGui.begin(title)
        ImGui.textWrapped(message)
        ImGui.end()
    }
}
