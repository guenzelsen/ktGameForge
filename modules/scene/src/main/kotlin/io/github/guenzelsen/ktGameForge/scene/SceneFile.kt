package io.github.guenzelsen.ktGameForge.scene

/** The root document for a saved scene. */
data class SceneFile(
    val version: Int = CURRENT_VERSION,
    val objects: List<ObjectFile> = emptyList(),
    val skybox: List<String>? = null,
    val settings: SceneSettings? = null,
) {
    companion object {
        const val CURRENT_VERSION = 4
    }
}
