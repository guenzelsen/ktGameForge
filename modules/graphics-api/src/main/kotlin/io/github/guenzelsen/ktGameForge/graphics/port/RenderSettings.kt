package io.github.guenzelsen.ktGameForge.graphics.port

/** Scene-wide rendering values. */
data class RenderSettings(
    val shadows: Boolean,
    val shadowResolution: Int,
    val shadowBias: Float,
    /** Half-size in world units of the area the shadow map covers. */
    val shadowExtent: Float,
    /** World x, y, z that the shadow map is centred below. */
    val shadowFocus: List<Float>,
    /** Distance fog; [fogColor] is sRGB. Fog is off when [fogEnabled] is false. */
    val fogEnabled: Boolean = false,
    val fogColor: List<Float> = listOf(0f, 0f, 0f),
    val fogStart: Float = 0f,
    val fogEnd: Float = 1f,
)
