package com.kotlin.game.engine.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

class LaunchSettings(args: Array<String>) {
    private val properties = Properties().apply {
        LaunchSettings::class.java.getResourceAsStream("/engine.properties")?.use { load(it) }
        args.firstOrNull { it.startsWith("--config=") }?.substringAfter('=')?.let { config ->
            Files.newBufferedReader(Path.of(config)).use { load(it) }
        }
    }
    val gameMode = "--game" in args || ("--editor" !in args && properties.getProperty("mode") == "game")
    val scenePath = args.firstOrNull { it.startsWith("--scene=") }?.substringAfter('=')?.let { Path.of(it).toAbsolutePath().normalize() }
    val startupScene: String = properties.getProperty("startupScene", "scenes/pressure-plate.scene.json")
    val inputPath = args.firstOrNull { it.startsWith("--input=") }?.substringAfter('=')?.let(Path::of)
}
