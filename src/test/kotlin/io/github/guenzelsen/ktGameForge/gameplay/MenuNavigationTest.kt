package io.github.guenzelsen.ktGameForge.gameplay

import imgui.ImGui
import imgui.flag.ImGuiConfigFlags
import imgui.type.ImInt
import io.github.guenzelsen.ktGameForge.graphics.port.GuiBackend
import io.github.guenzelsen.ktGameForge.graphics.port.ViewportSurface
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.GamepadSticks
import io.github.guenzelsen.ktGameForge.testing.FakeInputState
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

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
    private val gui = GuiSystem(backend, editor = false)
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

    private companion object {
        const val WIDTH = 1280f
        const val HEIGHT = 720f
        const val FRAME_SECONDS = 1f / 60f
    }
}
