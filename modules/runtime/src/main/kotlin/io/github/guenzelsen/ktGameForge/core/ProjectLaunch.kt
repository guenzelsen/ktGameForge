package io.github.guenzelsen.ktGameForge.core

import java.nio.file.Path

/** A project chosen in the overview, to open in the editor or, with [play], as a game. */
data class ProjectLaunch(
    val project: Path,
    val play: Boolean,
)
