package io.github.guenzelsen.ktGameForge.animation

/**
 * Animates one object. [target] is the slash-separated chain of object names from the animator's owner down to the
 * animated object; an empty target is the owner itself. Channels without keys leave the transform untouched.
 */
data class Track(
    val target: String = "",
    val position: List<Keyframe> = emptyList(),
    val rotation: List<Keyframe> = emptyList(),
    val scale: List<Keyframe> = emptyList(),
)
