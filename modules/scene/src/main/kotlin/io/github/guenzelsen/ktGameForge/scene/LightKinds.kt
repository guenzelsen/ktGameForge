package io.github.guenzelsen.ktGameForge.scene

/** Light kinds stored in scene files. */
object LightKinds {
    const val POINT = "point"
    const val DIRECTIONAL = "directional"
    val ALL = setOf(POINT, DIRECTIONAL)
}
