package com.kotlin.game.engine.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Parses startup mode and optional scene paths. */
class LaunchSettings(
    args: Array<String>,
) {
    private companion object {
        const val DEFAULT_PROPERTIES = "/engine.properties"
        const val CONFIG_ARGUMENT = "--config="
        const val GAME_ARGUMENT = "--game"
        const val EDITOR_ARGUMENT = "--editor"
        const val SCENE_ARGUMENT = "--scene="
        const val PROJECT_ARGUMENT = "--project="
        const val INPUT_ARGUMENT = "--input="
        const val MODE_PROPERTY = "mode"
        const val GAME_MODE = "game"
        const val STARTUP_SCENE_PROPERTY = "startupScene"
        const val DEFAULT_STARTUP_SCENE = "scenes/pressure-plate.scene.json"
    }

    private val properties =
        Properties().apply {
            LaunchSettings::class.java.getResourceAsStream(DEFAULT_PROPERTIES)?.use { load(it) }
            args.firstOrNull { it.startsWith(CONFIG_ARGUMENT) }?.substringAfter('=')?.let { config ->
                Files.newBufferedReader(Path.of(config)).use { load(it) }
            }
        }
    val gameMode = GAME_ARGUMENT in args || (EDITOR_ARGUMENT !in args && properties.getProperty(MODE_PROPERTY) == GAME_MODE)
    val scenePath =
        args
            .firstOrNull {
                it.startsWith(
                    SCENE_ARGUMENT,
                )
            }?.substringAfter('=')
            ?.let { Path.of(it).toAbsolutePath().normalize() }
    val projectPath =
        args
            .firstOrNull {
                it.startsWith(PROJECT_ARGUMENT)
            }?.substringAfter('=')
            ?.let { Path.of(it).toAbsolutePath().normalize() }
    val startupScene: String = properties.getProperty(STARTUP_SCENE_PROPERTY, DEFAULT_STARTUP_SCENE)
    val inputPath = args.firstOrNull { it.startsWith(INPUT_ARGUMENT) }?.substringAfter('=')?.let(Path::of)
}
