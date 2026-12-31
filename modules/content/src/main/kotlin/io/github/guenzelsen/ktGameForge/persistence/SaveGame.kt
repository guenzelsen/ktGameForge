package io.github.guenzelsen.ktGameForge.persistence

/**
 * Where the player resumes: a project-relative level scene and the last checkpoint reached in it. Object state is not
 * saved; the level is rebuilt from its scene, as a checkpoint restart does.
 */
data class SaveGame(
    val level: String,
    val checkpointId: String? = null,
    val version: Int = CURRENT_VERSION,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}
