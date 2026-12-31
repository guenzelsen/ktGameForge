package io.github.guenzelsen.ktGameForge.io

/** What the editor shows about a sound file. */
data class AudioInfo(
    val channels: Int,
    val sampleRate: Int,
    val seconds: Float,
)
