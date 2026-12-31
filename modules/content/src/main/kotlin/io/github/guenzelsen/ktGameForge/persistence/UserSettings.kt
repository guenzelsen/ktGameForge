package io.github.guenzelsen.ktGameForge.persistence

/**
 * What a player can set, stored once per user. Volumes run from 0 to 1. [bindings] holds only the actions the player
 * rebound, so the defaults of all others can still change.
 */
data class UserSettings(
    val masterVolume: Float = 1f,
    val effectsVolume: Float = 1f,
    val musicVolume: Float = 1f,
    val mouseSensitivity: Float = DEFAULT_MOUSE_SENSITIVITY,
    val fullscreen: Boolean = false,
    val vsync: Boolean = true,
    /** Samples per pixel; 1 turns anti-aliasing off. A device that cannot do the value uses a lower one. */
    val antiAliasing: Int = 1,
    val bindings: Map<String, Int> = emptyMap(),
    val version: Int = CURRENT_VERSION,
) {
    /** Throws [IllegalArgumentException] when a value is outside its range. */
    fun validate() {
        require(version == CURRENT_VERSION) { "Unsupported settings version $version" }
        listOf(masterVolume, effectsVolume, musicVolume).forEach {
            require(it in 0f..1f) { "Volumes must be between 0 and 1" }
        }
        require(mouseSensitivity in MIN_MOUSE_SENSITIVITY..MAX_MOUSE_SENSITIVITY) {
            "Mouse sensitivity must be between $MIN_MOUSE_SENSITIVITY and $MAX_MOUSE_SENSITIVITY"
        }
        require(antiAliasing in ANTI_ALIASING_SAMPLES) { "Anti-aliasing must be one of $ANTI_ALIASING_SAMPLES" }
        // Gson leaves fields null despite their declared types.
        @Suppress("USELESS_CAST")
        require((bindings as Map<*, *>?)?.values?.all { it != null } == true) { "Invalid key bindings" }
    }

    companion object {
        const val CURRENT_VERSION = 1
        val ANTI_ALIASING_SAMPLES = listOf(1, 2, 4)
        const val DEFAULT_MOUSE_SENSITIVITY = 0.1f
        const val MIN_MOUSE_SENSITIVITY = 0.02f
        const val MAX_MOUSE_SENSITIVITY = 0.5f
    }
}
