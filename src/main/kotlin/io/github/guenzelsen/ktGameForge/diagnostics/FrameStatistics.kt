package io.github.guenzelsen.ktGameForge.diagnostics

import kotlin.math.ceil

/** Summary of a millisecond timing distribution, using nearest-rank percentiles. */
data class FrameStatistics(
    val mean: Double,
    val p50: Double,
    val p95: Double,
    val p99: Double,
    val max: Double,
) {
    companion object {
        private const val MEDIAN = 50.0
        private const val P95 = 95.0
        private const val P99 = 99.0
        private const val PERCENT = 100.0

        /** Summarizes [samples]; all values are zero for an empty list. */
        fun of(samples: List<Double>): FrameStatistics {
            if (samples.isEmpty()) return FrameStatistics(0.0, 0.0, 0.0, 0.0, 0.0)
            val sorted = samples.sorted()
            return FrameStatistics(
                sorted.average(),
                percentile(sorted, MEDIAN),
                percentile(sorted, P95),
                percentile(sorted, P99),
                sorted.last(),
            )
        }

        /** Nearest-rank percentile of an ascending, non-empty list. */
        fun percentile(
            sorted: List<Double>,
            percent: Double,
        ): Double = sorted[(ceil(percent / PERCENT * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)]
    }

    override fun toString() = "mean %.3f ms, p50 %.3f ms, p95 %.3f ms, p99 %.3f ms, max %.3f ms".format(mean, p50, p95, p99, max)
}
