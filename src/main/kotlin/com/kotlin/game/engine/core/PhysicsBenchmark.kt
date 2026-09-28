package com.kotlin.game.engine.core

import com.kotlin.game.engine.physics.BroadPhase
import com.kotlin.game.engine.scene.*

object PhysicsBenchmark {
    fun run() {
        val objects = (0 until 1000).map { index -> GameObject(null).also {
            it.transform.position.set((index % 100) * 3f, 0f, (index / 100) * 3f)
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
        repeat(20) { brute(); broadPhase.overlaps() }
        val before = System.nanoTime(); repeat(100) { brute() }; val bruteMs = (System.nanoTime() - before) / 100_000_000.0
        val after = System.nanoTime(); repeat(100) { BroadPhase(objects).overlaps() }; val sweepMs = (System.nanoTime() - after) / 100_000_000.0
        check(bruteHits == broadPhase.overlaps().size)
        println("Physics benchmark: 1000 spaced colliders, 100 measured iterations after 20 warmups")
        println("Brute cached bounds: %.3f ms, 499500 checks; sweep including bounds rebuild: %.3f ms, %d checks".format(bruteMs, sweepMs, broadPhase.pairChecks))
        println("Machine: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}, Java ${System.getProperty("java.version")}, CPUs ${Runtime.getRuntime().availableProcessors()}")
    }
}
