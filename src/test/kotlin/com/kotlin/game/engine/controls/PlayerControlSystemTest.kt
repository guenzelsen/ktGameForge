package com.kotlin.game.engine.controls

import com.kotlin.game.engine.core.Simulation
import com.kotlin.game.engine.math.Camera
import com.kotlin.game.engine.scene.Scene
import com.kotlin.game.engine.testing.FakeInputState
import com.kotlin.game.engine.testing.player
import com.kotlin.game.engine.testing.simulation
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW.GLFW_KEY_W
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private companion object {
        const val WIDTH = 100
        const val HEIGHT = 100
        const val FLOATING_HEIGHT = 50f
        const val STEP = 1f / 60f
        const val WALK_STEPS = 30
        const val MINIMUM_TRAVEL = 1f
    }
}
