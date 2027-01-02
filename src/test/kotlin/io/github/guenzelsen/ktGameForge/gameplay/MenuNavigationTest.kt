package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui
import imgui.flag.ImGuiConfigFlags
import imgui.flag.ImGuiKey
import imgui.type.ImInt
import io.github.guenzelsen.ktGameForge.graphics.port.GuiBackend
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.GamepadSticks
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.FakeInputState
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Drives the real menus with a gamepad through ImGui, without a window. */
class MenuNavigationTest {
    private class HeadlessBackend : GuiBackend {
        var backendSawGamepadFlag = false

        override fun initialize() {
            ImGui.getIO().setIniFilename(null)
            ImGui.getIO().fonts.getTexDataAsRGBA32(ImInt(), ImInt())
        }

        override fun beginFrame() {
            val io = ImGui.getIO()
            io.setDisplaySize(WIDTH, HEIGHT)
            io.deltaTime = FRAME_SECONDS
            backendSawGamepadFlag = backendSawGamepadFlag || io.hasConfigFlags(ImGuiConfigFlags.NavEnableGamepad)
        }

        override fun render() = Unit

        override fun image(
            surface: ViewportSurface,
            width: Float,
            height: Float,
        ) = Unit

        override fun image(
            texture: TextureResource,
            width: Float,
            height: Float,
        ) = Unit

        override fun close() = Unit
    }

    private val backend = HeadlessBackend()
    private val gui = GuiSystem(backend, dockSpace = false)
    private val input = FakeInputState().also { it.gamepadSlot = 0 }
    private var newGames = 0
    private var quits = 0
    private val actions = GameMenuActions({}, { newGames++ }, {}, {}, {}, {}, {}, {}, {}, { quits++ })

    @AfterTest
    fun close() = gui.close()

    private fun frames(
        screen: GameScreen,
        count: Int = 4,
    ) = repeat(count) {
        gui.gamepadNavigation = screen != GameScreen.PLAYING
        gui.update(FRAME_SECONDS) { gui.feedGamepad(input) }
        GameMenus.render(GameMenuState(screen, "Title", "", "", false, false, null), actions)
        gui.render()
        input.update()
    }

    private fun pressA(screen: GameScreen) {
        input.press(GamepadButton.A)
        frames(screen)
        input.release(GamepadButton.A)
        frames(screen)
    }

    @Test
    fun `A activates the default button of a freshly opened menu`() {
        frames(GameScreen.TITLE)
        pressA(GameScreen.TITLE)
        assertEquals(1, newGames)
    }

    @Test
    fun `the left stick moves through the menu`() {
        frames(GameScreen.TITLE)
        repeat(3) {
            input.gamepadSticks = GamepadSticks(leftY = 1f)
            frames(GameScreen.TITLE)
            input.gamepadSticks = GamepadSticks()
            frames(GameScreen.TITLE)
        }
        pressA(GameScreen.TITLE)
        assertEquals(0, newGames)
        assertEquals(1, quits)
    }

    @Test
    fun `A held while a menu opens does not activate it`() {
        frames(GameScreen.PLAYING)
        input.press(GamepadButton.A)
        frames(GameScreen.PLAYING)
        frames(GameScreen.TITLE)
        assertEquals(0, newGames)
    }

    @Test
    fun `the platform backend never sees the gamepad flag`() {
        frames(GameScreen.TITLE)
        assertFalse(backend.backendSawGamepadFlag)
    }

    @Test
    fun `keys press buttons only while keyboard navigation is on`() {
        fun clicks(navigation: Boolean): Int {
            var clicks = 0

            fun frames() =
                repeat(4) {
                    gui.update(FRAME_SECONDS) {}
                    ImGui.begin("Toolbar")
                    repeat(3) { if (ImGui.button("Button $it")) clicks++ }
                    ImGui.end()
                    gui.render()
                }
            gui.keyboardNavigation = navigation
            frames()
            listOf(ImGuiKey.DownArrow, ImGuiKey.Space).forEach { key ->
                ImGui.getIO().addKeyEvent(key, true)
                frames()
                ImGui.getIO().addKeyEvent(key, false)
                frames()
            }
            return clicks
        }
        assertEquals(0, clicks(navigation = false))
        assertEquals(1, clicks(navigation = true))
    }

    /** Draws [content] until its window has settled, then returns the window's width. */
    private fun windowWidth(
        title: String,
        content: () -> Unit,
    ): Float {
        var width = 0f
        repeat(4) {
            gui.update(FRAME_SECONDS) {}
            content()
            // Reopening a window adds to it.
            ImGui.begin(title)
            width = ImGui.getWindowWidth()
            ImGui.end()
            gui.render()
        }
        return width
    }

    @Test
    fun `long control hints stay on the screen`() {
        val width = windowWidth("Gameplay") { GameplayHud.render(PuzzleSystem(Scene()), true, "Y Boost, ".repeat(100), null, null, {}, {}) }

        assertTrue(width < WIDTH / 2, "$width")
    }

    @Test
    fun `a long action label stays beside its key`() {
        val label = "Toggle the flashlight on your helmet, which needs a battery from the workshop"
        val row = BindingRow("flashlight", label, "F", null)
        var labelWidth = 0f

        val width =
            windowWidth("Settings") {
                labelWidth = ImGui.calcTextSize(label).x
                SettingsMenu.render(settingsWith(row), noSettingsActions)
            }

        assertTrue(width > labelWidth + KEY_BUTTON_WIDTH, "$width for a label of $labelWidth")
    }

    @Test
    fun `a percent sign in a game's text is drawn as it is`() {
        val text = "%".repeat(100)
        var textWidth = 0f
        val hud =
            windowWidth("Gameplay") {
                textWidth = ImGui.calcTextSize(text).x
                GameplayHud.render(PuzzleSystem(Scene()), true, "", text, null, {}, {})
            }
        assertTrue(hud > textWidth, "$hud for a text of $textWidth")

        val row = BindingRow("slow", "Slow", "F", text)
        val settings = windowWidth("Settings") { SettingsMenu.render(settingsWith(row), noSettingsActions) }
        assertTrue(settings > textWidth, "$settings for a text of $textWidth")
    }

    private fun settingsWith(row: BindingRow) = SettingsMenuState(1f, 1f, 1f, 1f, 0f..1f, false, true, 1, listOf(1), listOf(row), null, false, null)

    private val noSettingsActions = SettingsMenuActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private companion object {
        /** A little less than the button, as the headless font is smaller than the one sizes are given for. */
        const val KEY_BUTTON_WIDTH = 100f
        const val WIDTH = 1280f
        const val HEIGHT = 720f
        const val FRAME_SECONDS = 1f / 60f
    }
}
