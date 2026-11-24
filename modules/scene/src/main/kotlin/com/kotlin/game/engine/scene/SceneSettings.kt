package com.kotlin.game.engine.scene

/** Stores player spawn, shadow, fog and gameplay settings. */
data class SceneSettings(
    val spawn: List<Float> = listOf(0f, 1.8f, 6f),
    val shadows: Boolean = true,
    val shadowResolution: Int = 2048,
    val shadowBias: Float = 0.002f,
    val shadowExtent: Float = 25f,
    val objectives: List<ObjectiveSettings> = emptyList(),
    val exitText: String = "Reach the blue exit.",
    val completionText: String = "Level complete!",
    val player: PlayerSettings = PlayerSettings(),
    /** Whether distance fog blends distant surfaces towards [fogColor]. */
    val fogEnabled: Boolean = false,
    /** sRGB fog colour; match it to the skybox horizon. */
    val fogColor: List<Float> = listOf(DEFAULT_FOG_RED, DEFAULT_FOG_GREEN, DEFAULT_FOG_BLUE),
    /** Distance from the camera where fog starts. */
    val fogStart: Float = DEFAULT_FOG_START,
    /** Distance from the camera where surfaces are fully fogged. */
    val fogEnd: Float = DEFAULT_FOG_END,
) {
    companion object {
        const val DEFAULT_FOG_RED = 0.62f
        const val DEFAULT_FOG_GREEN = 0.72f
        const val DEFAULT_FOG_BLUE = 0.82f
        const val DEFAULT_FOG_START = 18f
        const val DEFAULT_FOG_END = 70f
    }
}
