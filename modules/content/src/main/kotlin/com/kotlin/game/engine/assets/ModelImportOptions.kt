package com.kotlin.game.engine.assets

import com.kotlin.game.engine.io.ImportSettings
import com.kotlin.game.engine.io.UpAxis

/**
 * Import options stored in a model's catalog settings.
 *
 * @property skipColliders node paths that get no generated collider.
 */
data class ModelImportOptions(
    val settings: ImportSettings = ImportSettings(),
    val generateColliders: Boolean = true,
    val skipColliders: Set<String> = emptySet(),
) {
    /** Writes the options as catalog settings. */
    fun toMap(): Map<String, String> = buildMap {
        put(SCALE, settings.scale.toString())
        put(UP_AXIS, settings.upAxis.name)
        put(GENERATE_COLLIDERS, generateColliders.toString())
        if (skipColliders.isNotEmpty()) put(SKIP_COLLIDERS, skipColliders.sorted().joinToString(SEPARATOR))
    }

    companion object {
        const val FORMAT = "format"
        const val PREFAB = "prefab"
        const val SCALE = "scale"
        const val UP_AXIS = "upAxis"
        const val GENERATE_COLLIDERS = "generateColliders"
        const val SKIP_COLLIDERS = "skipColliderNodes"
        /** Separates node paths in the stored and edited skip list. */
        const val SEPARATOR = "|"

        /** Reads options from catalog settings, throwing [IllegalArgumentException] for malformed values. */
        fun from(map: Map<String, String>): ModelImportOptions {
            val scale = map[SCALE]?.let { requireNotNull(it.toFloatOrNull()) { "Invalid import scale '$it'" } } ?: 1f
            val axis = map[UP_AXIS]?.let { value -> requireNotNull(UpAxis.entries.firstOrNull { it.name == value }) { "Invalid up axis '$value'" } } ?: UpAxis.Y
            val colliders = map[GENERATE_COLLIDERS]?.let { requireNotNull(it.toBooleanStrictOrNull()) { "Invalid generateColliders '$it'" } } ?: true
            val skip = map[SKIP_COLLIDERS]?.split(SEPARATOR)?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
            return ModelImportOptions(ImportSettings(scale, axis), colliders, skip)
        }
    }
}
