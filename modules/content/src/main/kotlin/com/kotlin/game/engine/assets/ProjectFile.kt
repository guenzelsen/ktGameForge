package com.kotlin.game.engine.assets

/** Portable project document. Asset paths are relative to the project root. */
data class ProjectFile(
    val version: Int = CURRENT_VERSION,
    val startupScene: String = "scenes/main.scene.json",
    val assets: List<ProjectAsset> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}
