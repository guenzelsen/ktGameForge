package io.github.guenzelsen.ktGameForge.persistence

/** The outcome of reading a save file. */
sealed interface SaveLoad {
    /** The project has no save. */
    data object Missing : SaveLoad

    /** A readable save. */
    data class Found(
        val save: SaveGame,
    ) : SaveLoad

    /** The file exists but cannot be used; [reason] is shown to the player. */
    data class Corrupt(
        val reason: String,
    ) : SaveLoad
}
