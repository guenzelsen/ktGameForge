package io.github.guenzelsen.ktGameForge.graphics.port

/** Paths of a backend's reloadable scene shader sources, relative to the shader directory or `/shaders` resource root. */
data class ShaderSourcePaths(
    val vertex: String,
    val fragment: String,
)
