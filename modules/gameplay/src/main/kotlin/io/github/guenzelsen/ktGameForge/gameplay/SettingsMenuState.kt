package io.github.guenzelsen.ktGameForge.gameplay

/** What the settings menu shows. Volumes run from 0 to 1. */
class SettingsMenuState(
    val masterVolume: Float,
    val effectsVolume: Float,
    val musicVolume: Float,
    val mouseSensitivity: Float,
    val sensitivityRange: ClosedFloatingPointRange<Float>,
    val fullscreen: Boolean,
    val vsync: Boolean,
    /** Samples per pixel in force; 1 is off. */
    val antiAliasing: Int,
    /** Sample counts the device supports. */
    val sampleCounts: List<Int>,
    val bindings: List<BindingRow>,
    /** The action waiting for its new key, or null. */
    val capturing: String?,
    /** Set from the frame a capture starts until the frame after it ends, so the captured press activates nothing. */
    val locked: Boolean,
    val notice: String?,
)
