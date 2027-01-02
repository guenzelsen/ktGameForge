package io.github.guenzelsen.ktGameForge.core

/** A Gradle task of a game repository that the project overview starts. */
enum class GameTask(
    val taskName: String,
) {
    EDITOR("editor"),
    PLAY("play"),
}
