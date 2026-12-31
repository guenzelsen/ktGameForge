package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.gameplay.PressurePlate
import io.github.guenzelsen.ktGameForge.kernel.FixedStepClock
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.puzzle
import io.github.guenzelsen.ktGameForge.testing.update
import org.junit.jupiter.api.Test
import kotlin.test.*

class PhysicsSystemTest {
    private companion object {
        val RENDER_RATES = listOf(30, 60, 144)
        const val CRATE_SIZE = 1f
        const val WALL_THICKNESS = 0.1f
        const val THROW_SPEED = 120f
        const val SETTLE_SECONDS = 2f
        const val FOLLOW_UP_SECONDS = 0.1f
        const val REST_TOLERANCE = 0.001f
        const val FLOOR_TOP = 0f
        const val FLOOR_THICKNESS = 1f
    }

    private fun solid(
        type: String,
        size: List<Float>,
        x: Float = 0f,
        y: Float = 0f,
        gravity: Boolean = true,
    ) = GameObject(null).also {
        it.transform.position.set(x, y, 0f)
        it.setComponents(
            listOf(
                ComponentFile(type = ComponentTypes.COLLIDER, halfExtents = size.map { s -> s / 2f }),
                ComponentFile(type = ComponentTypes.RIGID_BODY, body = type, gravity = gravity),
            ),
        )
    }

    private fun floor() = solid(BodyTypes.STATIC, listOf(40f, FLOOR_THICKNESS, 40f), y = FLOOR_TOP - FLOOR_THICKNESS / 2f)

    private fun crate(
        x: Float = 0f,
        y: Float,
    ) = solid(BodyTypes.DYNAMIC, listOf(CRATE_SIZE, CRATE_SIZE, CRATE_SIZE), x, y)

    private fun run(
        scene: Scene,
        hz: Int,
        seconds: Float,
        onFrame: () -> Unit = {},
    ) {
        val clock = FixedStepClock()
        repeat((seconds * hz).toInt()) {
            clock.advance(1.0 / hz) { scene.update(it) }
            onFrame()
        }
    }

    @Test fun `thrown crate never passes a thin wall`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val wall = solid(BodyTypes.STATIC, listOf(WALL_THICKNESS, 4f, 4f), x = 5f, y = 2f)
            val thrown = crate(y = 2f).also { it.velocity.x = THROW_SPEED }
            listOf(floor(), wall, thrown).forEach(scene::add)
            run(scene, hz, 1f) {
                assertTrue(thrown.transform.position.x < wall.transform.position.x, "tunnelled at $hz Hz")
            }
        }
    }

    @Test fun `dropped crate rests on the floor without hovering`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val dropped = crate(y = 6f)
            listOf(floor(), dropped).forEach(scene::add)
            run(scene, hz, SETTLE_SECONDS)
            assertEquals(CRATE_SIZE / 2f, dropped.transform.position.y, REST_TOLERANCE, "hovering at $hz Hz")
        }
    }

    @Test fun `three crate stack settles and stays still`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val crates = (0..2).map { crate(y = CRATE_SIZE / 2f + it * (CRATE_SIZE + 0.05f)) }
            (listOf(floor()) + crates).forEach(scene::add)
            run(scene, hz, SETTLE_SECONDS)
            val settled = crates.map { it.transform.position.y }
            run(scene, hz, 1f)
            crates.forEachIndexed { i, c ->
                assertEquals(CRATE_SIZE / 2f + i * CRATE_SIZE, c.transform.position.y, REST_TOLERANCE, "crate $i at $hz Hz")
                assertEquals(settled[i], c.transform.position.y, 1e-4f, "crate $i moved after settling at $hz Hz")
            }
        }
    }

    @Test fun `crate resting on a pressure plate keeps it active`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val plate = solid(BodyTypes.TRIGGER, listOf(1.5f, 0.2f, 1.5f), y = 0.1f, gravity = false)
            plate.components.add(PressurePlate(ComponentFile(type = ComponentTypes.BEHAVIOR)))
            val dropped = crate(y = 3f)
            listOf(floor(), plate, dropped).forEach(scene::add)
            run(scene, hz, SETTLE_SECONDS)
            assertTrue(scene.puzzle.plateActive, "plate inactive at $hz Hz")
            run(scene, hz, 1f)
            assertTrue(scene.puzzle.plateActive, "plate released at $hz Hz")
        }
    }

    @Test fun `moving crate pushes a crate in its way`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val pusher = crate(x = 0f, y = CRATE_SIZE / 2f).also { it.velocity.x = 12f }
            val pushed = crate(x = 1.2f, y = CRATE_SIZE / 2f)
            listOf(floor(), pusher, pushed).forEach(scene::add)
            run(scene, hz, 1f)
            assertTrue(pushed.transform.position.x > 1.4f, "not pushed at $hz Hz")
            assertTrue(pusher.transform.position.x < pushed.transform.position.x - CRATE_SIZE + REST_TOLERANCE, "overlap at $hz Hz")
        }
    }

    @Test fun `resting crate sleeps and wakes when its floor disappears`() {
        val scene = Scene()
        val ground = floor()
        val resting = crate(y = CRATE_SIZE / 2f)
        listOf(ground, resting).forEach(scene::add)
        run(scene, 60, SETTLE_SECONDS)
        assertTrue(resting.sleeping)
        scene.gameObjects.remove(ground)
        run(scene, 60, 0.5f)
        assertFalse(resting.sleeping)
        assertTrue(resting.transform.position.y < CRATE_SIZE / 2f)
    }

    @Test fun `thrown sleeping crate wakes`() {
        val scene = Scene()
        val resting = crate(y = CRATE_SIZE / 2f)
        listOf(floor(), resting).forEach(scene::add)
        run(scene, 60, SETTLE_SECONDS)
        assertTrue(resting.sleeping)
        resting.velocity.x = 5f
        run(scene, 60, 0.2f)
        assertFalse(resting.sleeping)
        assertTrue(resting.transform.position.x > 0.1f)
    }

    private fun platform(
        x: Float,
        y: Float,
        width: Float = 3f,
    ) = solid(BodyTypes.KINEMATIC, listOf(width, 0.4f, width), x, y, gravity = false)

    @Test fun `kinematic platform carries a crate it supports`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val mover = platform(0f, 1f)
            val riding = crate(y = 1.2f + CRATE_SIZE / 2f)
            listOf(floor(), mover, riding).forEach(scene::add)
            run(scene, hz, SETTLE_SECONDS)
            val startX = riding.transform.position.x
            run(scene, hz, 1f) { mover.transform.position.x += 2f / hz }
            run(scene, hz, FOLLOW_UP_SECONDS) // physics applies a mover's displacement on the step after it moved
            assertEquals(2f, riding.transform.position.x - startX, 0.05f, "crate not carried at $hz Hz")
            assertEquals(1.2f + CRATE_SIZE / 2f, riding.transform.position.y, 0.01f, "crate left the platform at $hz Hz")
        }
    }

    @Test fun `kinematic mover pushes a crate and is not pushed back`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val mover = platform(-3f, 1.5f, width = 1f).also { it.transform.scale.set(1f, 4f, 1f) }
            val blocked = crate(x = -1f, y = CRATE_SIZE / 2f)
            listOf(floor(), mover, blocked).forEach(scene::add)
            run(scene, hz, 0.2f)
            run(scene, hz, 1f) { mover.transform.position.x += 3f / hz }
            run(scene, hz, FOLLOW_UP_SECONDS)
            assertTrue(blocked.transform.position.x > 0.9f, "crate not pushed at $hz Hz")
            assertEquals(-3f + 3f, mover.transform.position.x, 0.01f)
            assertTrue(blocked.transform.position.x - CRATE_SIZE / 2f >= mover.transform.position.x + 0.5f - 0.01f, "overlap at $hz Hz")
        }
    }

    @Test fun `crate cannot push a kinematic body`() {
        val scene = Scene()
        val wall = platform(3f, 1f, width = 1f).also { it.transform.scale.set(1f, 5f, 1f) }
        val thrown = crate(y = CRATE_SIZE / 2f).also { it.velocity.x = 20f }
        listOf(floor(), wall, thrown).forEach(scene::add)
        run(scene, 60, 1f)
        assertEquals(3f, wall.transform.position.x)
        assertTrue(thrown.transform.position.x < wall.transform.position.x)
    }
}
