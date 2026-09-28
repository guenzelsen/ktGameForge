package com.kotlin.game.engine.core

class FixedStepClock(
    private val stepSeconds: Double = 1.0 / 60.0,
    private val maxSteps: Int = 5,
) {
    private var accumulatedSeconds = 0.0

    fun reset() { accumulatedSeconds = 0.0 }

    fun advance(frameSeconds: Double, update: (Float) -> Unit) {
        val maxCatchUp = stepSeconds * maxSteps
        accumulatedSeconds = (accumulatedSeconds + frameSeconds.coerceAtLeast(0.0).coerceAtMost(maxCatchUp))
            .coerceAtMost(maxCatchUp)
        var steps = 0
        while (accumulatedSeconds >= stepSeconds && steps < maxSteps) {
            update(stepSeconds.toFloat())
            accumulatedSeconds -= stepSeconds
            steps++
        }
    }
}
