package io.github.guenzelsen.ktGameForge.document

import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes

/** Stable serialized property names used for component overrides. Renaming one needs the shipped files converted. */
object ComponentProperties {
    /** The property holding a behavior's declared settings; prefabs override each of its entries separately. */
    const val CUSTOM = "custom"

    private val keysByType =
        mapOf(
            ComponentTypes.MESH_RENDERER to listOf("color", "texture", "normalTexture", "specular", "shininess") +
                listOf("alphaMode", "alphaCutoff", "opacity"),
            ComponentTypes.COLLIDER to listOf("center", "halfExtents", "shape", "layer", "mask"),
            ComponentTypes.RIGID_BODY to listOf("body", "gravity"),
            ComponentTypes.LIGHT to listOf("color", "intensity", "range", "lightKind"),
            ComponentTypes.INTERACTABLE to listOf("distance"),
            ComponentTypes.BEHAVIOR to listOf("behavior", "target", "travel", "sound", CUSTOM),
            ComponentTypes.ANIMATOR to listOf("clips", "clip", "loopMode", "speed", "autoPlay"),
            ComponentTypes.SOUND_SOURCE to listOf("sound", "volume", "range", "loop"),
        )

    /** Returns persisted properties relevant to a component type. */
    fun keys(type: String): List<String> = keysByType[type] ?: error("Unknown component type '$type'")

    /** Ensures every serialized component property has a stable override identifier. */
    fun validateSchema() {
        val persisted =
            ComponentFile::class.java.declaredFields
                .map { it.name }
                .toSet() - "type"
        val covered = keysByType.values.flatten().toSet()
        require(persisted == covered) { "Component override schema does not cover ${persisted - covered}; stale ${covered - persisted}" }
    }
}
