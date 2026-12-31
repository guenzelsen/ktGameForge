package io.github.guenzelsen.ktGameForge.kernel

/** Advances simulation at a fixed rate with a bounded catch-up interval. */
class FixedStepClock(
    private val stepSeconds: Double = STEP_SECONDS,
    private val maxSteps: Int = MAX_CATCH_UP_STEPS,
) {
    companion object {
        const val STEP_SECONDS = 1.0 / 60.0
        const val MAX_CATCH_UP_STEPS = 5
    }

    private var accumulatedSeconds = 0.0

    /** Clears accumulated state. */
    fun reset() {
        accumulatedSeconds = 0.0
    }

    /** Processes elapsed time in fixed simulation steps. */
    fun advance(
        frameSeconds: Double,
        update: (Float) -> Unit,
    ) {
        val maxCatchUp = stepSeconds * maxSteps
        accumulatedSeconds =
            (accumulatedSeconds + frameSeconds.coerceAtLeast(0.0).coerceAtMost(maxCatchUp))
                .coerceAtMost(maxCatchUp)
        var steps = 0
        while (accumulatedSeconds >= stepSeconds && steps < maxSteps) {
            update(stepSeconds.toFloat())
            accumulatedSeconds -= stepSeconds
            steps++
        }
    }
}
