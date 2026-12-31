package io.github.guenzelsen.ktGameForge.assets

/** Portable project document. Asset paths are relative to the project root. */
data class ProjectFile(
    val version: Int = CURRENT_VERSION,
    val assets: List<ProjectAsset> = emptyList(),
    /** Stable identity that names the player's save file. Required; the empty default only lets validation report it. */
    val id: String = "",
    /** Shown on the game's title screen; blank means the project folder name. */
    val title: String = "",
    /** Scenes played in order. Required; the editor opens the first. */
    val levels: List<String> = emptyList(),
    /** Whether the game takes gamepad input. */
    val gamepad: Boolean = true,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}
