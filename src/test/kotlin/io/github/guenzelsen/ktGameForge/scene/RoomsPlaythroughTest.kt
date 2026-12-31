package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gameplay.Door
import io.github.guenzelsen.ktGameForge.kernel.FixedStepClock
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.testing.StubGraphicsResources
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.puzzle
import io.github.guenzelsen.ktGameForge.testing.update
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Plays the three generated rooms of the linked-rooms game with the player and crate physics, at several render rates. */
class RoomsPlaythroughTest {
    private companion object {
        val STEP_SECONDS = FixedStepClock.STEP_SECONDS.toFloat()
        const val EYE_HEIGHT = 1.6f
        const val WALK_SPEED = 3f
        const val THROW_SPEED = 25f
        const val THROW_PITCH_DEGREES = 35.0
        const val SETTLE_SECONDS = 6f
        const val LEDGE_TOP = 3.4f
        const val DECK_TOP = 2.4f
        const val HEIGHT_TOLERANCE = 0.1f
        const val ROOM_THREE_Z = -48f
        const val ROOM_FOUR_Z = -64f
        const val ROOM_FIVE_Z = -80f
        const val CRATE_REST_HEIGHT = 0.6f
        const val CRATE_SIZE = 1f

        /** Offset from the room centre of a spot on the floor just before the ramp's low edge. */
        const val RAMP_APPROACH = 9f
        const val PLATFORM_FAR_X = 3.3f
        const val CROSSING_SECONDS = 12f
        const val CLIMB_SECONDS = 8f

        /** Space left between stacked crates so they start free of contact. */
        const val CRATE_GAP = 0.05f
    }

    /** Loads one level of the sample; the generated rooms are its second. */
    private fun withSample(
        level: Int = 1,
        block: (Scene) -> Unit,
    ) {
        AssetManager(StubGraphicsResources).use { assets ->
            assets.project = ProjectFiles.open(Path.of("samples/linked-rooms"))
            val scene = Scene()
            ScenePersistence.apply(scene, SceneFiles.read(levelPath(assets, level)), assets, refreshPrefabs = true)
            try {
                block(scene)
            } finally {
                scene.cleanup()
            }
        }
    }

    private fun levelPath(
        assets: AssetManager,
        level: Int,
    ) = assets.project!!.let { it.resolve(it.levels[level]) }

    private fun Scene.named(name: String) = objects().first { it.name == name }

    private fun feet(scene: Scene) = scene.player.position.y - EYE_HEIGHT

    private fun run(
        scene: Scene,
        seconds: Float,
        onStep: () -> Unit = {},
    ) = repeat((seconds / STEP_SECONDS).toInt()) {
        scene.update(STEP_SECONDS)
        onStep()
    }

    private fun stand(
        scene: Scene,
        x: Float,
        feetY: Float,
        z: Float,
    ) = scene.player.teleport(Vector3f(x, feetY + EYE_HEIGHT, z))

    /** Throws [crate] from the player's hand at [THROW_PITCH_DEGREES] up, towards -Z, the way the throw button does. */
    private fun throwCrate(
        crate: GameObject,
        x: Float,
        z: Float,
    ) {
        crate.transform.position.set(x, 1.4f, z)
        val pitch = Math.toRadians(THROW_PITCH_DEGREES)
        crate.velocity.set(0f, (THROW_SPEED * sin(pitch)).toFloat(), (-THROW_SPEED * cos(pitch)).toFloat())
    }

    @Test fun `generated sample validates`() {
        assertTrue(ProjectExports.validate(ProjectFiles.open(Path.of("samples/linked-rooms"))).isEmpty())
    }

    @Test fun `room three crate thrown over the fence opens the gate`() =
        withSample { scene ->
            val gate = scene.named("Room 3 gate")
            val closedY = gate.transform.position.y
            val plate = scene.named("Room 3 plate")
            val crate = scene.named("Room 3 crate A")
            run(scene, STEP_SECONDS * 2)
            assertFalse(gate.component<Door>()!!.open)
            throwCrate(crate, 0f, ROOM_THREE_Z + 7f)
            run(scene, SETTLE_SECONDS)
            assertTrue(plate.colliderBounds()!!.intersects(crate.colliderBounds()!!), "crate landed at ${crate.transform.position}")
            assertTrue(gate.component<Door>()!!.open)
            assertTrue(gate.transform.position.y > closedY + 3f, "gate did not rise")
        }

    @Test fun `room three throw works at every render rate`() {
        for (rate in listOf(30, 60, 144)) {
            withSample { scene ->
                val clock = FixedStepClock()
                throwCrate(scene.named("Room 3 crate A"), 0f, ROOM_THREE_Z + 7f)
                repeat((SETTLE_SECONDS * rate).toInt()) { clock.advance(1.0 / rate) { scene.update(it) } }
                assertTrue(scene.named("Room 3 gate").component<Door>()!!.open, "gate closed at $rate Hz")
            }
        }
    }

    @Test fun `room three fence blocks the player while the gate is closed`() =
        withSample { scene ->
            stand(scene, 0f, 0f, ROOM_THREE_Z + 5f)
            scene.player.intent.walk
                .set(0f, 0f, -WALK_SPEED)
            run(scene, 5f)
            assertTrue(scene.player.position.z > ROOM_THREE_Z, "player passed the closed gate at ${scene.player.position}")
        }

    @Test fun `room four ledge cannot be climbed without a crate staircase`() =
        withSample { scene ->
            stand(scene, 0f, 0f, ROOM_FOUR_Z + 5f)
            assertTrue(climbTowardLedge(scene) < LEDGE_TOP - HEIGHT_TOLERANCE, "reached the ledge with no crates")
        }

    @Test fun `room four stack of two crates reaches the ledge but one does not`() =
        withSample { scene ->
            val faceZ = ROOM_FOUR_Z + 1f
            val base = scene.named("Room 4 crate A")
            val upper = scene.named("Room 4 crate B")
            base.transform.position.set(0f, CRATE_REST_HEIGHT, faceZ + CRATE_SIZE / 2 + CRATE_GAP)
            upper.transform.position.set(0f, CRATE_REST_HEIGHT + CRATE_SIZE, base.transform.position.z)
            run(scene, 2f)
            assertTrue(
                upper.transform.position.y > CRATE_SIZE + CRATE_SIZE / 2 - HEIGHT_TOLERANCE,
                "stack collapsed: ${upper.transform.position}",
            )
            // A player on top of one crate (1 m) cannot clear the ledge; on top of two (2 m) a jump does. Reaching the
            // two-crate top from a third, 1 m crate is a rise of 1 m, well inside the 1.78 m jump.
            stand(scene, 0f, CRATE_SIZE, base.transform.position.z + 3f)
            upper.transform.position.set(0f, CRATE_REST_HEIGHT, base.transform.position.z + 3f)
            base.transform.position.set(8f, CRATE_REST_HEIGHT, base.transform.position.z)
            stand(scene, 0f, CRATE_SIZE, upper.transform.position.z)
            assertTrue(climbTowardLedge(scene) < LEDGE_TOP - HEIGHT_TOLERANCE, "one crate was enough")
        }

    @Test fun `room four player on a two crate stack jumps onto the ledge`() =
        withSample { scene ->
            val faceZ = ROOM_FOUR_Z + 1f
            scene
                .named("Room 4 crate A")
                .transform.position
                .set(0f, CRATE_REST_HEIGHT, faceZ + CRATE_SIZE / 2 + CRATE_GAP)
            scene
                .named("Room 4 crate B")
                .transform.position
                .set(0f, CRATE_REST_HEIGHT + CRATE_SIZE, faceZ + CRATE_SIZE / 2 + CRATE_GAP)
            run(scene, 2f)
            stand(scene, 0f, 2 * CRATE_SIZE, faceZ + CRATE_SIZE / 2 + CRATE_GAP)
            assertTrue(climbTowardLedge(scene) >= LEDGE_TOP - HEIGHT_TOLERANCE, "two crates were not enough")
        }

    /** Walks towards the ledge, jumping whenever grounded, and returns the highest foot height. */
    private fun climbTowardLedge(scene: Scene): Float {
        scene.player.intent.walk
            .set(0f, 0f, -WALK_SPEED)
        var best = 0f
        run(scene, CLIMB_SECONDS) {
            if (scene.player.grounded) scene.player.intent.jumpRequested = true
            best = maxOf(best, feet(scene))
        }
        return best
    }

    @Test fun `room five ramp climbs to the deck`() =
        withSample { scene ->
            stand(scene, -5.4f, 0f, ROOM_FIVE_Z + RAMP_APPROACH)
            scene.player.intent.walk
                .set(0f, 0f, -WALK_SPEED)
            var highest = 0f
            run(scene, 5f) { highest = maxOf(highest, feet(scene)) }
            assertTrue(highest >= DECK_TOP - HEIGHT_TOLERANCE, "ramp top not reached, highest $highest")
        }

    @Test fun `room five platform carries the player to the exit deck`() =
        withSample { scene ->
            val platform = scene.named("Room 5 platform")
            val exit = scene.named("Final exit")
            stand(scene, platform.transform.position.x, DECK_TOP, platform.transform.position.z)
            scene.player.intent.walk
                .zero()
            // Ride until the platform reaches the exit deck, staying on it the whole way.
            var steps = 0
            while (platform.transform.position.x < PLATFORM_FAR_X && steps++ < CROSSING_SECONDS / STEP_SECONDS) {
                scene.update(STEP_SECONDS)
                assertEquals(DECK_TOP, feet(scene), HEIGHT_TOLERANCE, "player left the platform at x=${platform.transform.position.x}")
            }
            assertTrue(platform.transform.position.x >= PLATFORM_FAR_X, "platform never arrived")
            scene.player.intent.walk
                .set(WALK_SPEED, 0f, 0f)
            run(scene, 1.5f)
            assertTrue(scene.player.position.x > 5.2f, "player did not step onto the deck: ${scene.player.position}")
            assertEquals(DECK_TOP, feet(scene), HEIGHT_TOLERANCE)
            assertFalse(scene.puzzle.canComplete(), "the exit must stay closed until the earlier rooms are solved")
            scene
                .objects()
                .first {
                    it.name == "Room 4 checkpoint"
                }.let { scene.puzzle.restoreCheckpoint(listOf(it.transform.position.x, 1.8f, it.transform.position.z), it.id.toString()) }
            scene.player.teleport(Vector3f(exit.transform.position.x, DECK_TOP + EYE_HEIGHT, exit.transform.position.z))
            scene.update(STEP_SECONDS)
            assertTrue(scene.puzzle.completed, "exit not reached at ${scene.player.position}")
        }

    @Test fun `first level objectives lead to its exit`() =
        withSample(level = 0) { scene ->
            assertTrue(scene.puzzle.objective().startsWith("Room 1"))
            solvePlate(scene, 1)
            scene.player.position.set(0f, 1.8f, -12f)
            scene.update(0f)
            assertTrue(scene.puzzle.objective().startsWith("Room 2"), scene.puzzle.objective())
            solvePlate(scene, 2)
            val exit = scene.named("Final exit").transform.position
            scene.player.position.set(exit.x, 1.8f, exit.z)
            scene.update(0f)
            assertTrue(scene.puzzle.completed)
        }

    private fun solvePlate(
        scene: Scene,
        index: Int,
    ) {
        val room = scene.named("Puzzle room $index")
        val plate = room.children.first { it.name == "Pressure plate" }
        room.children
            .first { it.name == "Puzzle crate" }
            .transform.position
            .set(plate.transform.position.x, CRATE_REST_HEIGHT, plate.transform.position.z)
        scene.update(0f)
    }

    @Test fun `second level objectives advance and survive a checkpoint restart`() =
        withSample { scene ->
            assertTrue(scene.puzzle.objective().startsWith("Room 3"), scene.puzzle.objective())
            scene.player.position.set(0f, 1.8f, ROOM_THREE_Z - 2.5f)
            scene.update(0f)
            assertTrue(scene.puzzle.objective().startsWith("Room 4"), scene.puzzle.objective())
            scene.player.position.set(0f, 1.8f, ROOM_FOUR_Z - 4f)
            scene.update(0f)
            assertTrue(scene.puzzle.objective().startsWith("Room 5"), scene.puzzle.objective())
            val checkpoint = scene.puzzle.checkpointSpawn!!
            val checkpointId = scene.puzzle.checkpointId!!
            assertEquals(listOf(0f, 1.8f, ROOM_FOUR_Z - 4f), checkpoint)
            // Restart: the rebuilt scene keeps the checkpoint's progress.
            val file = ScenePersistence.capture(scene)
            AssetManager(StubGraphicsResources).use { assets ->
                assets.project = ProjectFiles.open(Path.of("samples/linked-rooms"))
                val fresh = Scene()
                ScenePersistence.apply(fresh, file, assets, refreshPrefabs = true)
                assertEquals(checkpoint, fresh.puzzle.resumeAt(checkpointId))
                assertTrue(fresh.puzzle.objective().startsWith("Room 5"), fresh.puzzle.objective())
                assertFalse(fresh.puzzle.completed)
                fresh.cleanup()
            }
            assertTrue(scene.puzzle.canComplete())
            stand(scene, 6.4f, DECK_TOP, ROOM_FIVE_Z - 4f)
            scene.update(0f)
            assertTrue(scene.puzzle.completed)
        }

    @Test fun `second level spawn keeps the player inside the entrance wall`() =
        withSample { scene ->
            val spawn = scene.settings.spawn
            scene.player.teleport(Vector3f(spawn[0], spawn[1], spawn[2]))
            scene.player.intent.walk
                .set(0f, 0f, WALK_SPEED)
            run(scene, 3f)
            assertTrue(scene.player.position.z < ROOM_THREE_Z + 8f, "walked out of the level at ${scene.player.position}")
            assertEquals(0f, feet(scene), HEIGHT_TOLERANCE)
        }
}
