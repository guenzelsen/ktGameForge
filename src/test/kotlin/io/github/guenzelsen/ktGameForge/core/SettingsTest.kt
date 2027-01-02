package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.audio.api.VolumeGroup
import io.github.guenzelsen.ktGameForge.controls.InputActionNames
import io.github.guenzelsen.ktGameForge.controls.InputActions
import io.github.guenzelsen.ktGameForge.graphics.port.AntiAliasing
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.persistence.UserSettings
import io.github.guenzelsen.ktGameForge.persistence.UserSettingsStore
import io.github.guenzelsen.ktGameForge.testing.FakeAudioOutput
import io.github.guenzelsen.ktGameForge.testing.FakeInputState
import io.github.guenzelsen.ktGameForge.testing.FakeWindow
import org.junit.jupiter.api.io.TempDir
import org.lwjgl.glfw.GLFW.GLFW_KEY_K
import org.lwjgl.glfw.GLFW.GLFW_KEY_S
import org.lwjgl.glfw.GLFW.GLFW_KEY_TAB
import org.lwjgl.glfw.GLFW.GLFW_KEY_W
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsTest {
    @TempDir
    lateinit var directory: Path

    private val file get() = directory.resolve("user/settings.json")

    private fun launch(vararg args: String) = LaunchSettings(arrayOf(*args), packagedProject = null)

    private fun session(vararg args: String) = SettingsSession(UserSettingsStore(file), override = launch(*args)::override)

    @Test
    fun `choices survive a restart`() {
        val first = session()
        first.change { it.copy(masterVolume = 0.25f, fullscreen = true, bindings = mapOf(InputActionNames.JUMP to GLFW_KEY_K)) }
        first.flush()

        val second = session()
        assertEquals(0.25f, second.current.masterVolume)
        assertTrue(second.current.fullscreen)
        assertEquals(mapOf(InputActionNames.JUMP to GLFW_KEY_K), second.current.bindings)
        assertNull(second.notice)
    }

    @Test
    fun `the command line wins over saved settings without being saved`() {
        session().apply {
            change { it.copy(musicVolume = 0.5f, vsync = true) }
            flush()
        }

        val overridden = session("--no-vsync", "--music-volume=0.1")
        assertFalse(overridden.current.vsync)
        assertEquals(0.1f, overridden.current.musicVolume)
        overridden.change { it.copy(effectsVolume = 0.7f) }
        overridden.flush()

        val plain = session()
        assertTrue(plain.current.vsync)
        assertEquals(0.5f, plain.current.musicVolume)
        assertEquals(0.7f, plain.current.effectsVolume)
    }

    @Test
    fun `a damaged file is reported and kept until the player changes something`() {
        Files.createDirectories(file.parent)
        Files.writeString(file, "{\"masterVolume\": 7}")

        val session = session()
        assertEquals(1f, session.current.masterVolume)
        assertNotNull(session.notice)
        session.flush()
        assertEquals("{\"masterVolume\": 7}", Files.readString(file))

        session.change { it.copy(vsync = false) }
        session.flush()
        assertNull(session.notice)
        assertFalse(session().current.vsync)
    }

    @Test
    fun `a failed write is reported and retried`() {
        Files.writeString(directory.resolve("user"), "a file where the folder should be")
        val session = session()
        session.change { it.copy(vsync = false) }
        session.flush()
        assertNotNull(session.notice)

        Files.delete(directory.resolve("user"))
        session.flush()
        assertNull(session.notice)
        assertFalse(session().current.vsync)
    }

    @Test
    fun `command-line values are validated`() {
        assertFailsWith<IllegalArgumentException> { launch("--master-volume=2") }
        assertFailsWith<IllegalArgumentException> { launch("--mouse-sensitivity=fast") }
        assertFailsWith<IllegalArgumentException> { launch("--vsync", "--no-vsync") }
    }

    @Test
    fun `a packaged app starts its bundled game unless told otherwise`() {
        val packaged = LaunchSettings(emptyArray(), packagedProject = directory.toString())
        assertTrue(packaged.gameMode)
        assertEquals(directory, packaged.projectPath)

        val other = directory.resolve("other")
        val editor = LaunchSettings(arrayOf("--editor", "--project=$other"), packagedProject = directory.toString())
        assertFalse(editor.gameMode)
        assertEquals(other, editor.projectPath)
    }

    @Test
    fun `the overview appears only when nothing says what to run`() {
        assertTrue(launch().showsOverview)
        assertTrue(launch("--editor", "--window=800x600").showsOverview)
        listOf("--game", "--project=$directory", "--scene=level.json", "--smoke-test", "--editor-smoke-test", "--soak-test").forEach {
            assertFalse(launch(it).showsOverview, it)
        }
        assertFalse(LaunchSettings(emptyArray(), packagedProject = directory.toString()).showsOverview)
    }

    @Test
    fun `a project chosen in the overview replaces only mode and document`() {
        val original = arrayOf("--editor", "--project=old", "--scene=old.json", "--msaa=2")

        val played = LaunchSettings.argumentsFor(original, ProjectLaunch(directory, play = true))
        assertEquals(listOf("--msaa=2", "--game", "--project=$directory"), played.toList())
        val edited = launch(*LaunchSettings.argumentsFor(original, ProjectLaunch(directory, play = false)))
        assertFalse(edited.gameMode)
        assertEquals(directory, edited.projectPath)
    }

    /** A device that supports up to 4x and records the requested sample count. */
    private class FakeAntiAliasing : AntiAliasing {
        override val supportedSampleCounts = listOf(1, 2, 4)
        var broken = false
        override var sampleCount = 1
            set(value) {
                check(!broken) { "out of memory" }
                field = value
            }
    }

    private class Rig(
        val session: SettingsSession,
        val actions: InputActions = InputActions(),
    ) {
        val input = FakeInputState()
        val audio = FakeAudioOutput()
        val window = FakeWindow()
        val camera = Camera(1, 1)
        val antiAliasing = FakeAntiAliasing()
        val controller = SettingsController(session, actions, input, audio, window, camera, antiAliasing, fullscreenAllowed = true)
        val menu = controller.menuActions {}

        /** One frame: the capture reads the input, then the frame ends. */
        fun frame(cancel: Boolean = false): Boolean {
            val captured = controller.updateCapture(cancel)
            input.update()
            controller.apply()
            return captured
        }

        fun row(action: String) = controller.menuState().bindings.first { it.action == action }
    }

    @Test
    fun `settings reach the window, audio and camera`() {
        val rig = Rig(session("--fullscreen"))
        rig.controller.apply()
        assertEquals(true, rig.window.fullscreen)
        assertEquals(true, rig.window.vsync)

        rig.menu.setVsync(false)
        rig.menu.setMusicVolume(0.3f)
        rig.menu.setMouseSensitivity(0.2f)
        rig.menu.setAntiAliasing(4)
        rig.controller.apply()
        assertEquals(4, rig.antiAliasing.sampleCount)
        assertEquals(false, rig.window.vsync)
        assertEquals(0.3f, rig.audio.volumes[VolumeGroup.MUSIC])
        assertEquals(0.2f, rig.camera.sensitivity)
    }

    @Test
    fun `rebinding captures the next key and reports conflicts`() {
        val rig = Rig(session())
        rig.menu.rebind(InputActionNames.FORWARD)
        assertTrue(rig.frame())
        assertEquals(InputActionNames.FORWARD, rig.controller.menuState().capturing)

        rig.input.press(GLFW_KEY_S)
        assertTrue(rig.frame())
        assertNull(rig.controller.menuState().capturing)
        assertEquals(GLFW_KEY_S, rig.actions.key(InputActionNames.FORWARD))
        assertEquals("Move back", rig.row(InputActionNames.FORWARD).conflict)
        assertEquals("Move forward", rig.row(InputActionNames.BACK).conflict)

        rig.menu.resetBindings()
        rig.controller.apply()
        assertEquals(GLFW_KEY_W, rig.actions.key(InputActionNames.FORWARD))
        assertNull(rig.row(InputActionNames.BACK).conflict)
    }

    @Test
    fun `capture can be cancelled and refuses reserved keys`() {
        val rig = Rig(session())
        rig.menu.rebind(InputActionNames.JUMP)
        assertTrue(rig.frame(cancel = true))
        assertFalse(rig.frame())

        rig.menu.rebind(InputActionNames.JUMP)
        rig.input.press(GLFW_KEY_TAB)
        rig.frame()
        assertNull(rig.controller.menuState().capturing)
        assertTrue(
            rig.session.current.bindings
                .isEmpty(),
        )
        assertNotNull(rig.controller.menuState().notice)
    }

    @Test
    fun `a game's own action is listed, rebound and reset without touching other games`() {
        val session = session()
        session.change { it.copy(bindings = mapOf("other/BOOST" to GLFW_KEY_K)) }
        val boost = InputActionDeclaration.key("test/BOOST", "Boost", Key.F)
        val rig = Rig(session, InputActions(gameActions = listOf(boost)))
        assertEquals("Boost", rig.row(boost.id).name)

        rig.menu.rebind(boost.id)
        rig.input.press(GLFW_KEY_S)
        rig.frame()
        assertEquals(GLFW_KEY_S, rig.actions.key(boost.id))
        assertEquals("Move back", rig.row(boost.id).conflict)
        assertEquals("Boost", rig.row(InputActionNames.BACK).conflict)

        rig.menu.resetBindings()
        rig.controller.apply()
        assertEquals(Key.F.code, rig.actions.key(boost.id))
        assertEquals(mapOf("other/BOOST" to GLFW_KEY_K), session.current.bindings)
    }

    @Test
    fun `throw captures a mouse button`() {
        val rig = Rig(session())
        rig.menu.rebind(InputActionNames.THROW_BUTTON)
        rig.input.pressButton(1)
        rig.frame()
        assertEquals(1, rig.actions.throwButton)
    }

    @Test
    fun `an input file wins over saved bindings until the action is rebound`() {
        val input = Files.writeString(directory.resolve("actions.properties"), "jump=$GLFW_KEY_K")
        val session = session()
        session.change { it.copy(bindings = mapOf(InputActionNames.JUMP to GLFW_KEY_S)) }
        val rig = Rig(session, InputActions(input))
        rig.controller.apply()
        assertEquals(GLFW_KEY_K, rig.actions.key(InputActionNames.JUMP))

        rig.menu.rebind(InputActionNames.JUMP)
        rig.input.press(GLFW_KEY_W)
        rig.frame()
        assertEquals(GLFW_KEY_W, rig.actions.key(InputActionNames.JUMP))
    }

    @Test
    fun `anti-aliasing is saved, overridden by the command line and validated`() {
        session().apply {
            change { it.copy(antiAliasing = 2) }
            flush()
        }

        assertEquals(2, session().current.antiAliasing)
        assertEquals(4, session("--msaa=4").current.antiAliasing)
        assertFailsWith<IllegalArgumentException> { launch("--msaa=3") }
        assertFailsWith<IllegalArgumentException> { launch("--msaa=high") }
    }

    @Test
    fun `a failed anti-aliasing change is reported and not saved`() {
        val rig = Rig(session())
        rig.menu.setAntiAliasing(2)
        rig.controller.apply()

        rig.antiAliasing.broken = true
        rig.menu.setAntiAliasing(4)
        rig.controller.apply()
        rig.controller.apply()
        assertNotNull(rig.controller.menuState().notice)
        rig.controller.close()
        assertEquals(2, session().current.antiAliasing)

        rig.antiAliasing.broken = false
        rig.menu.setAntiAliasing(4)
        rig.controller.apply()
        assertNull(rig.controller.menuState().notice)
        assertEquals(4, rig.antiAliasing.sampleCount)
    }

    @Test
    fun `a failed command-line sample count leaves the saved choice alone`() {
        session().apply {
            change { it.copy(antiAliasing = 2) }
            flush()
        }

        val rig = Rig(session("--msaa=4"))
        rig.antiAliasing.broken = true
        rig.controller.apply()
        assertNotNull(rig.controller.menuState().notice)
        assertEquals(1, rig.session.current.antiAliasing)
        rig.controller.close()
        assertEquals(2, session().current.antiAliasing)
    }

    @Test
    fun `anti-aliasing lowered by the renderer is reported and can be chosen again`() {
        val rig = Rig(session())
        rig.menu.setAntiAliasing(4)
        rig.controller.apply()
        rig.controller.apply()
        assertNull(rig.controller.menuState().notice)

        rig.antiAliasing.sampleCount = 2
        rig.controller.apply()
        assertNotNull(rig.controller.menuState().notice)
        assertEquals(2, rig.session.current.antiAliasing)

        rig.menu.setAntiAliasing(4)
        rig.controller.apply()
        assertEquals(4, rig.antiAliasing.sampleCount)
        assertNull(rig.controller.menuState().notice)
    }

    @Test
    fun `smoke runs neither read nor write`() {
        val session = SettingsSession(null, UserSettings(vsync = false))
        session.change { it.copy(masterVolume = 0f) }
        session.flush()
        assertFalse(session.current.vsync)
        assertFalse(Files.exists(file))
    }
}
