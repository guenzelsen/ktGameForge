package com.kotlin.game.engine.graphics.port

/** Scene-wide rendering values. */
data class RenderSettings(
    val shadows: Boolean,
    val shadowResolution: Int,
    val shadowBias: Float,
    /** Half-size in world units of the area the shadow map covers. */
    val shadowExtent: Float,
    /** World x, y, z that the shadow map is centred below. */
    val shadowFocus: List<Float>,
)
