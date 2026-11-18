package com.kotlin.game.engine.scene

/** Stores player spawn and shadow settings. */
data class SceneSettings(
    val spawn: List<Float> = listOf(0f, 1.8f, 6f),
    val shadows: Boolean = true,
    val shadowResolution: Int = 2048,
    val shadowBias: Float = 0.002f,
    val shadowExtent: Float = 25f,
    val objectives: List<ObjectiveSettings> = emptyList(),
    val exitText: String = "Reach the blue exit.",
    val completionText: String = "Level complete!",
    val player: PlayerSettings = PlayerSettings()
)
