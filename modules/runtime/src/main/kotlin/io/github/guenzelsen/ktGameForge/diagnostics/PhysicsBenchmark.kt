package io.github.guenzelsen.ktGameForge.diagnostics

import io.github.guenzelsen.ktGameForge.core.Simulation
import io.github.guenzelsen.ktGameForge.math.AABB
import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.physics.BroadPhase
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.Collider
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameModule
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import org.joml.Vector3f

/** Measures broad-phase and brute-force collision work. */
object PhysicsBenchmark {
    private const val OBJECT_COUNT = 1000
    private const val OBJECTS_PER_ROW = 100
    private const val OBJECT_SPACING = 3f
    private const val WARMUP_ITERATIONS = 20
    private const val MEASURED_ITERATIONS = 100
    private const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
    private const val MOVING_BODY_COUNT = 20
    private const val MOVING_BODY_HEIGHT = 5f
    private const val MOVING_BODY_SPEED = 2f
    private const val STEP_SECONDS = 1f / 60f
    private const val QUERY_ITERATIONS = 2000

    /** Runs the built-in diagnostic; its scene steps include the systems of [game]. */
    fun run(game: GameModule) {
        val objects =
            (0 until OBJECT_COUNT).map { index ->
                GameObject(null).also {
                    it.transform.position.set(
                        (index % OBJECTS_PER_ROW) * OBJECT_SPACING,
                        0f,
                        (index / OBJECTS_PER_ROW) * OBJECT_SPACING,
                    )
                    it.components.add(Collider())
                }
            }
        val broadPhase = BroadPhase(objects)
        val entries = broadPhase.entries
        var bruteHits = 0

        fun brute() {
            bruteHits = 0
            for (i in entries.indices) {
                for (j in i + 1 until entries.size) {
                    if (entries[i].bounds.intersects(entries[j].bounds)) bruteHits++
                }
            }
        }
        repeat(WARMUP_ITERATIONS) {
            brute()
            broadPhase.overlaps()
        }
        val before = System.nanoTime()
        repeat(MEASURED_ITERATIONS) { brute() }
        val bruteMs = (System.nanoTime() - before) / NANOSECONDS_PER_MILLISECOND / MEASURED_ITERATIONS
        val after = System.nanoTime()
        repeat(MEASURED_ITERATIONS) { BroadPhase(objects).overlaps() }
        val sweepMs = (System.nanoTime() - after) / NANOSECONDS_PER_MILLISECOND / MEASURED_ITERATIONS
        check(bruteHits == broadPhase.overlaps().size)
        val bruteChecks = OBJECT_COUNT.toLong() * (OBJECT_COUNT - 1) / 2
        println(
            "Physics benchmark: $OBJECT_COUNT spaced colliders, $MEASURED_ITERATIONS measured iterations after $WARMUP_ITERATIONS warmups",
        )
        println(
            "Brute cached bounds: %.3f ms, %d checks; sweep including bounds rebuild: %.3f ms, %d checks".format(
                bruteMs,
                bruteChecks,
                sweepMs,
                broadPhase.pairChecks,
            ),
        )
        measureQueries(objects, game)
        println(
            "Machine: ${System.getProperty(
                "os.name",
            )} ${System.getProperty(
                "os.arch",
            )}, Java ${System.getProperty("java.version")}, CPUs ${Runtime.getRuntime().availableProcessors()}",
        )
    }

    /** Times movement queries, raycasts, and whole scene steps over the same colliders plus a few moving bodies. */
    private fun measureQueries(
        statics: List<GameObject>,
        game: GameModule,
    ) {
        val scene = Scene()
        statics.forEach(scene::add)
        repeat(MOVING_BODY_COUNT) { index ->
            scene.add(
                GameObject(null).also {
                    it.transform.position.set(index * OBJECT_SPACING, MOVING_BODY_HEIGHT, 0f)
                    it.velocity.x = MOVING_BODY_SPEED
                    it.setComponents(
                        listOf(ComponentFile(), ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.DYNAMIC, gravity = false)),
                    )
                },
            )
        }
        val simulation = Simulation(scene, game)
        val probe = AABB(Vector3f(-0.25f), Vector3f(0.25f))
        val ray = Ray(Vector3f(0f, 0.5f, -OBJECT_SPACING), Vector3f(0f, 0f, 1f))

        fun time(
            iterations: Int,
            work: () -> Unit,
        ): Double {
            repeat(WARMUP_ITERATIONS) { work() }
            val start = System.nanoTime()
            repeat(iterations) { work() }
            return (System.nanoTime() - start) / NANOSECONDS_PER_MILLISECOND / iterations
        }
        val collide = time(QUERY_ITERATIONS) { simulation.physics.isColliding(probe, null) }
        val cast = time(QUERY_ITERATIONS) { simulation.physics.raycast(ray) }
        val step = time(MEASURED_ITERATIONS) { simulation.step(STEP_SECONDS) }
        println(
            "Queries over ${statics.size + MOVING_BODY_COUNT} objects: isColliding %.4f ms, raycast %.4f ms, scene step with $MOVING_BODY_COUNT moving bodies %.3f ms"
                .format(
                    collide,
                    cast,
                    step,
                ),
        )
    }
}
