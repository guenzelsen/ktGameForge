package io.github.guenzelsen.ktGameForge.scene

/** Component names stored in scene files. */
object ComponentTypes {
    const val MESH_RENDERER = "meshRenderer"
    const val COLLIDER = "collider"
    const val RIGID_BODY = "rigidBody"
    const val LIGHT = "light"
    const val INTERACTABLE = "interactable"
    const val BEHAVIOR = "behavior"
    const val ANIMATOR = "animator"
    const val SOUND_SOURCE = "soundSource"
    val ALL = setOf(MESH_RENDERER, COLLIDER, RIGID_BODY, LIGHT, INTERACTABLE, BEHAVIOR, ANIMATOR, SOUND_SOURCE)
}
