package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.core.Simulation
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.GamepadSticks
import io.github.guenzelsen.ktGameForge.kernel.FixedStepClock
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.FakeInputState
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.simulation
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.GLFW_KEY_D
import org.lwjgl.glfw.GLFW.GLFW_KEY_W
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerControlSystemTest {
    private class Rig {
        val scene = Scene()
        val simulation: Simulation = scene.simulation
        val input = FakeInputState().also { it.press(GLFW_KEY_W) }
        val camera = Camera(WIDTH, HEIGHT)
        val controller = PlayerController(camera, input, scene)
        val control = PlayerControlSystem(controller, input).also(simulation::install)
        val start = Vector3f(0f, FLOATING_HEIGHT, 0f)

        init {
            controller.teleport(start)
        }

        fun run(steps: Int) = repeat(steps) { simulation.step(STEP) }

        fun travelled() = Vector3f(scene.player.position.x - start.x, 0f, scene.player.position.z - start.z).length()
    }

    @Test
    fun `held walk key moves the player and the camera follows`() {
        val rig = Rig()
        rig.run(WALK_STEPS)
        assertTrue(rig.travelled() > MINIMUM_TRAVEL, "player did not walk")
        assertEquals(rig.scene.player.position.x, rig.camera.position.x, 1e-4f)
        assertEquals(rig.scene.player.position.z, rig.camera.position.z, 1e-4f)
    }

    @Test
    fun `a disabled control system leaves the player standing`() {
        val rig = Rig()
        rig.control.enabled = false
        rig.run(WALK_STEPS)
        assertEquals(0f, rig.travelled(), 1e-4f)
    }

    @Test
    fun `an unlocked cursor stops movement`() {
        val rig = Rig()
        rig.input.setCursorMode(false)
        rig.run(WALK_STEPS)
        assertEquals(0f, rig.travelled(), 1e-4f)
    }

    @Test
    fun `two keys walk no faster than one`() {
        val rig = Rig()
        rig.input.press(GLFW_KEY_D)
        rig.run(1)
        assertEquals(
            rig.scene.settings.player.walkSpeed,
            rig.scene.player.intent.walk
                .length(),
            1e-4f,
        )
    }

    @Test
    fun `the left stick walks in proportion and ignores drift`() {
        val rig = Rig()
        rig.input.release(GLFW_KEY_W)
        val speed = rig.scene.settings.player.walkSpeed

        rig.input.gamepadSticks = GamepadSticks(leftY = -0.1f)
        rig.run(1)
        assertEquals(
            0f,
            rig.scene.player.intent.walk
                .length(),
            1e-4f,
        )

        rig.input.gamepadSticks = GamepadSticks(leftY = -0.5f)
        rig.run(1)
        val half =
            rig.scene.player.intent.walk
                .length()
        assertTrue(half > 0f && half < speed)

        rig.input.gamepadSticks = GamepadSticks(leftX = 1f, leftY = -1f)
        rig.input.press(GLFW_KEY_W)
        rig.run(1)
        assertEquals(
            speed,
            rig.scene.player.intent.walk
                .length(),
            1e-4f,
        )
    }

    @Test
    fun `a jump held while a menu closes waits for release`() {
        val rig = Rig()
        rig.input.press(GamepadButton.A)
        rig.controller.blockJumpUntilReleased()
        rig.controller.update(STEP, uiBusy = false)
        assertFalse(rig.scene.player.intent.jumpRequested)

        rig.input.release(GamepadButton.A)
        rig.controller.update(STEP, uiBusy = false)
        rig.input.press(GamepadButton.A)
        rig.controller.update(STEP, uiBusy = false)
        assertTrue(rig.scene.player.intent.jumpRequested)
    }

    @Test
    fun `the right stick turns the camera while the cursor is captured`() {
        val rig = Rig()
        val camera = CameraController(rig.camera, rig.input)
        rig.input.gamepadSticks = GamepadSticks(rightX = 1f)
        camera.update(mouseCaptured = false, deltaTime = 0.1f)
        val turned = rig.camera.rotation.y
        assertTrue(turned > 0f)

        rig.input.setCursorMode(false)
        camera.update(mouseCaptured = true, deltaTime = 0.1f)
        assertEquals(turned, rig.camera.rotation.y)
    }

    @Test
    fun `a slow frame turns the camera no further than the catch-up limit`() {
        fun turnedBy(deltaTime: Float): Float {
            val rig = Rig()
            rig.input.gamepadSticks = GamepadSticks(rightX = 1f)
            CameraController(rig.camera, rig.input).update(mouseCaptured = false, deltaTime)
            return rig.camera.rotation.y
        }
        val limit = (FixedStepClock.STEP_SECONDS * FixedStepClock.MAX_CATCH_UP_STEPS).toFloat()
        assertEquals(turnedBy(limit), turnedBy(1f), 1e-4f)
        assertTrue(turnedBy(STEP) < turnedBy(limit))
    }

    private companion object {
        const val WIDTH = 100
        const val HEIGHT = 100
        const val FLOATING_HEIGHT = 50f
        const val STEP = 1f / 60f
        const val WALK_STEPS = 30
        const val MINIMUM_TRAVEL = 1f
    }
}
