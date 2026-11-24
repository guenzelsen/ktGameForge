package com.kotlin.game.engine.diagnostics

import com.kotlin.game.engine.core.Simulation
import com.kotlin.game.engine.math.AABB
import com.kotlin.game.engine.math.Ray
import com.kotlin.game.engine.physics.BroadPhase
import com.kotlin.game.engine.scene.BodyTypes
import com.kotlin.game.engine.scene.Collider
import com.kotlin.game.engine.scene.ComponentFile
import com.kotlin.game.engine.scene.ComponentTypes
import com.kotlin.game.engine.scene.GameObject
import com.kotlin.game.engine.scene.Scene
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

    /** Runs the built-in diagnostic. */
    fun run() {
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
        measureQueries(objects)
        println(
            "Machine: ${System.getProperty(
                "os.name",
            )} ${System.getProperty(
                "os.arch",
            )}, Java ${System.getProperty("java.version")}, CPUs ${Runtime.getRuntime().availableProcessors()}",
        )
    }

    /** Times movement queries, raycasts, and whole scene steps over the same colliders plus a few moving bodies. */
    private fun measureQueries(statics: List<GameObject>) {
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
        val simulation = Simulation(scene)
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
