package com.kotlin.game.engine.core

import com.kotlin.game.engine.physics.BroadPhase
import com.kotlin.game.engine.scene.*

/** Measures broad-phase and brute-force collision work. */
object PhysicsBenchmark {
    private const val OBJECT_COUNT = 1000
    private const val OBJECTS_PER_ROW = 100
    private const val OBJECT_SPACING = 3f
    private const val WARMUP_ITERATIONS = 20
    private const val MEASURED_ITERATIONS = 100
    private const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0

    /** Runs the built-in diagnostic. */
    fun run() {
        val objects = (0 until OBJECT_COUNT).map { index -> GameObject(null).also {
            it.transform.position.set(
                (index % OBJECTS_PER_ROW) * OBJECT_SPACING,
                0f,
                (index / OBJECTS_PER_ROW) * OBJECT_SPACING
            )
            it.components.add(Collider())
        } }
        val broadPhase = BroadPhase(objects)
        val entries = broadPhase.entries
        var bruteHits = 0
        fun brute() {
            bruteHits = 0
            for (i in entries.indices) for (j in i + 1 until entries.size) {
                if (entries[i].bounds.intersects(entries[j].bounds)) bruteHits++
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
        println("Physics benchmark: $OBJECT_COUNT spaced colliders, $MEASURED_ITERATIONS measured iterations after $WARMUP_ITERATIONS warmups")
        println("Brute cached bounds: %.3f ms, %d checks; sweep including bounds rebuild: %.3f ms, %d checks".format(bruteMs, bruteChecks, sweepMs, broadPhase.pairChecks))
        println("Machine: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}, Java ${System.getProperty("java.version")}, CPUs ${Runtime.getRuntime().availableProcessors()}")
    }
}
