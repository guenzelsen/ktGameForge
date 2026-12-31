package io.github.guenzelsen.ktGameForge.physics

import io.github.guenzelsen.ktGameForge.kernel.FixedStepClock
import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ColliderShapes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.update
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.math.round
import kotlin.math.tan
import kotlin.test.*

class CharacterControllerTest {
    private companion object {
        val RENDER_RATES = listOf(30, 60, 144)
        const val EYE_HEIGHT = 1.6f
        const val FLOOR_HALF = 40f
        const val RAMP_HEIGHT = 1f
        const val RAMP_DEPTH = 4f
        const val RAMP_SLOPE_UNDER_LIMIT = 40f
        const val RAMP_SLOPE_OVER_LIMIT = 46f
        const val WALK_SPEED = 2f
        const val CRATE_SIZE = 1f
        const val POSITION_TOLERANCE = 0.02f
        const val SETTLE_SECONDS = 1f
    }

    private fun solid(
        body: String,
        size: List<Float>,
        x: Float = 0f,
        y: Float = 0f,
        gravity: Boolean = false,
        shape: String = ColliderShapes.BOX,
    ) = GameObject(null).also {
        it.transform.position.set(x, y, 0f)
        it.setComponents(
            listOf(
                ComponentFile(type = ComponentTypes.COLLIDER, shape = shape, halfExtents = size.map { s -> s / 2f }),
                ComponentFile(type = ComponentTypes.RIGID_BODY, body = body, gravity = gravity),
            ),
        )
    }

    /** A box whose top is at y = 0. */
    private fun floor(
        x: Float = 0f,
        halfWidth: Float = FLOOR_HALF,
    ) = solid(BodyTypes.STATIC, listOf(halfWidth * 2f, 1f, FLOOR_HALF * 2f), x, -0.5f)

    /** A ramp of [RAMP_HEIGHT] whose low edge is at local -x; the solid sits on y = 0 and rises toward +x. */
    private fun ramp(
        x: Float,
        degrees: Float,
    ): GameObject {
        val run = RAMP_HEIGHT / tan(Math.toRadians(degrees.toDouble())).toFloat()
        return GameObject(null).also {
            it.transform.position.set(x, RAMP_HEIGHT / 2f, 0f)
            it.setComponents(
                listOf(
                    ComponentFile(
                        type = ComponentTypes.COLLIDER,
                        shape = ColliderShapes.RAMP,
                        halfExtents =
                            listOf(
                                run / 2f,
                                RAMP_HEIGHT / 2f,
                                RAMP_DEPTH,
                            ),
                    ),
                    ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.STATIC, gravity = false),
                ),
            )
        }
    }

    private fun rampRun(degrees: Float) = RAMP_HEIGHT / tan(Math.toRadians(degrees.toDouble())).toFloat()

    private fun placePlayer(
        scene: Scene,
        x: Float,
        feetY: Float = 0f,
        z: Float = 0f,
    ) {
        scene.player.teleport(Vector3f(x, feetY + EYE_HEIGHT, z))
    }

    private fun feet(scene: Scene) = scene.player.position.y - EYE_HEIGHT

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

    private fun walk(
        scene: Scene,
        speed: Float,
    ) {
        scene.player.intent.walk
            .set(speed, 0f, 0f)
    }

    @Test fun `walks up a ramp below the slope limit onto the plateau`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val run = rampRun(RAMP_SLOPE_UNDER_LIMIT)
            // The plateau starts where the ramp ends and is as high as the ramp.
            val plateau = solid(BodyTypes.STATIC, listOf(10f, RAMP_HEIGHT, RAMP_DEPTH * 2f), run / 2f + 5f, RAMP_HEIGHT / 2f)
            listOf(floor(), ramp(0f, RAMP_SLOPE_UNDER_LIMIT), plateau).forEach(scene::add)
            placePlayer(scene, -run / 2f - 1f)
            walk(scene, WALK_SPEED)
            run(scene, hz, 3f)
            assertEquals(RAMP_HEIGHT, feet(scene), POSITION_TOLERANCE, "feet did not reach the plateau at $hz Hz")
            assertTrue(scene.player.position.x > run / 2f, "did not pass the ramp at $hz Hz")
        }
    }

    @Test fun `stops at a ramp above the slope limit`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val run = rampRun(RAMP_SLOPE_OVER_LIMIT)
            listOf(floor(), ramp(0f, RAMP_SLOPE_OVER_LIMIT)).forEach(scene::add)
            placePlayer(scene, -run / 2f - 1f)
            walk(scene, WALK_SPEED)
            run(scene, hz, 3f)
            assertTrue(feet(scene) < POSITION_TOLERANCE, "climbed a steep ramp at $hz Hz (feet ${feet(scene)})")
            assertTrue(scene.player.position.x < 0f, "walked past a steep ramp at $hz Hz")
        }
    }

    @Test fun `steps onto a ledge 0_3 units high`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val ledgeHeight = 0.3f
            // The ledge spans x 2.5..12.5, so the player walks into its face from the left.
            listOf(floor(), solid(BodyTypes.STATIC, listOf(10f, ledgeHeight, 10f), 7.5f, ledgeHeight / 2f)).forEach(scene::add)
            placePlayer(scene, 0f)
            walk(scene, WALK_SPEED)
            run(scene, hz, 2f)
            assertEquals(ledgeHeight, feet(scene), POSITION_TOLERANCE, "did not step onto the ledge at $hz Hz")
            assertTrue(scene.player.position.x > 3f, "stopped at the ledge at $hz Hz")
        }
    }

    @Test fun `rides a kinematic platform it stands on`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val platformSpeed = 1f
            val platform = solid(BodyTypes.KINEMATIC, listOf(4f, 0.4f, 4f), 0f, 1f)
            listOf(floor(), platform).forEach(scene::add)
            placePlayer(scene, 0f, feetY = 1.2f)
            run(scene, hz, SETTLE_SECONDS)
            val startX = scene.player.position.x
            run(scene, hz, 2f) { platform.transform.position.x += platformSpeed / hz }
            // The last frame moved the platform after its final step; one more step carries the body to match.
            scene.update(1f / hz)
            assertEquals(startX + 2f * platformSpeed, scene.player.position.x, POSITION_TOLERANCE, "not carried at $hz Hz")
            assertEquals(1.2f, feet(scene), POSITION_TOLERANCE, "left the platform at $hz Hz")
        }
    }

    @Test fun `pushes a crate in its way`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            val crate = solid(BodyTypes.DYNAMIC, listOf(CRATE_SIZE, CRATE_SIZE, CRATE_SIZE), 3f, CRATE_SIZE / 2f, gravity = true)
            listOf(floor(), crate).forEach(scene::add)
            placePlayer(scene, 0f)
            run(scene, hz, SETTLE_SECONDS)
            val startX = crate.transform.position.x
            walk(scene, WALK_SPEED)
            run(scene, hz, 2f)
            assertTrue(crate.transform.position.x > startX + 1f, "crate was not pushed at $hz Hz")
            assertTrue(scene.player.position.x < crate.transform.position.x, "player passed through the crate at $hz Hz")
        }
    }

    @Test fun `an overhang at head height stops the body`() {
        for (hz in RENDER_RATES) {
            val scene = Scene()
            // A beam whose underside sits at 1.5 units, below the 1.8 unit head, spans x 0..4 at the walking line.
            listOf(floor(), solid(BodyTypes.STATIC, listOf(4f, 1.5f, 10f), 2f, 2.25f)).forEach(scene::add)
            placePlayer(scene, -3f)
            walk(scene, WALK_SPEED)
            run(scene, hz, 3f)
            assertTrue(scene.player.position.x < 0f, "walked under a head-height overhang at $hz Hz")
            assertEquals(0f, feet(scene), POSITION_TOLERANCE, "lifted by the overhang at $hz Hz")
        }
    }

    @Test fun `jumps within the coyote window after walking off a ledge`() {
        assertTrue(jumpRose(hz = 60, jumpAfterSeconds = 0.05f))
        assertTrue(jumpRose(hz = 30, jumpAfterSeconds = 0.05f))
        assertTrue(jumpRose(hz = 144, jumpAfterSeconds = 0.05f))
    }

    @Test fun `refuses a jump after the coyote window`() {
        for (hz in RENDER_RATES) assertFalse(jumpRose(hz, jumpAfterSeconds = 0.25f), "jump accepted late at $hz Hz")
    }

    /** Walks off a ledge, requests a jump [jumpAfterSeconds] after leaving it, and reports whether the body rose. */
    private fun jumpRose(
        hz: Int,
        jumpAfterSeconds: Float,
    ): Boolean {
        val scene = Scene()
        val delayPerStep = 1f / hz
        val delaySteps = round(jumpAfterSeconds / delayPerStep).toInt()
        scene.add(floor(x = -FLOOR_HALF, halfWidth = FLOOR_HALF)) // floor occupies x < 0 only
        placePlayer(scene, -0.5f)
        walk(scene, WALK_SPEED)
        var leftAt = -1
        var before = 0f
        var rose = false
        repeat(hz * 2) { step ->
            if (leftAt >= 0 && step == leftAt + delaySteps) {
                scene.player.intent.jumpRequested = true
                before = feet(scene)
            }
            scene.update(delayPerStep)
            if (leftAt < 0 && !scene.player.grounded) leftAt = step
            if (leftAt >= 0 && step == leftAt + delaySteps + 1) rose = feet(scene) > before
        }
        return rose
    }

    @Test fun `ramp contact normal points away from the ramp`() {
        val run = rampRun(RAMP_SLOPE_UNDER_LIMIT)
        val rampObject = ramp(0f, RAMP_SLOPE_UNDER_LIMIT)
        val box = AABB(Vector3f(-run / 2f - 2f, 0.5f, -0.25f), Vector3f(-run / 2f - 1.5f, 1.5f, 0.25f))
        val hit = PhysicsSolver.obstacleSweep(box, Vector3f(3f, 0f, 0f), rampObject)
        assertNotNull(hit)
        assertTrue(hit.normal.x < 0f && hit.normal.y > 0f, "normal ${hit.normal} should face up and back toward the player")
        assertEquals(1f, hit.normal.length(), 1e-4f)
        assertTrue(hit.time in 0f..1f)
    }
}
