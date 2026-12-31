package io.github.guenzelsen.ktGameForge.io

/** Import-time adjustments applied to the root of a node-based model. */
data class ImportSettings(
    val scale: Float = 1f,
    val upAxis: UpAxis = UpAxis.Y,
) {
    init {
        require(scale.isFinite() && scale > 0f) { "Import scale must be positive" }
    }
}
