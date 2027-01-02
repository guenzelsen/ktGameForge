package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.diagnostics.SmokeHarness
import io.github.guenzelsen.ktGameForge.persistence.UserSettings
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * Parses startup mode, optional paths, and the settings given on the command line.
 *
 * @param packagedProject the game project a packaged app starts with, or null outside a package.
 */
class LaunchSettings(
    args: Array<String>,
    packagedProject: String? = System.getProperty(PACKAGED_PROJECT_PROPERTY),
) {
    companion object {
        /** System property that a packaged app sets to its bundled game project. */
        const val PACKAGED_PROJECT_PROPERTY = "kge.packagedProject"

        private const val FULLSCREEN_ARGUMENT = "--fullscreen"
        private const val WINDOWED_ARGUMENT = "--windowed"
        private const val VSYNC_ARGUMENT = "--vsync"
        private const val NO_VSYNC_ARGUMENT = "--no-vsync"
        private const val MSAA_ARGUMENT = "--msaa="
        private const val SENSITIVITY_ARGUMENT = "--mouse-sensitivity="
        private const val MASTER_VOLUME_ARGUMENT = "--master-volume="
        private const val EFFECTS_VOLUME_ARGUMENT = "--effects-volume="
        private const val MUSIC_VOLUME_ARGUMENT = "--music-volume="
        private const val DEFAULT_PROPERTIES = "/engine.properties"
        private const val CONFIG_ARGUMENT = "--config="
        private const val GAME_ARGUMENT = "--game"
        private const val EDITOR_ARGUMENT = "--editor"
        private const val SCENE_ARGUMENT = "--scene="
        private const val PROJECT_ARGUMENT = "--project="
        private const val INPUT_ARGUMENT = "--input="
        private const val MODE_PROPERTY = "mode"
        private const val GAME_MODE = "game"
        private const val STARTUP_SCENE_PROPERTY = "startupScene"
        private const val DEFAULT_STARTUP_SCENE = "scenes/pressure-plate.scene.json"

        /** The arguments that start [launch], keeping everything in [args] that does not choose a mode or document. */
        fun argumentsFor(
            args: Array<String>,
            launch: ProjectLaunch,
        ): Array<String> {
            val kept =
                args.filterNot {
                    it == GAME_ARGUMENT || it == EDITOR_ARGUMENT || it.startsWith(PROJECT_ARGUMENT) || it.startsWith(SCENE_ARGUMENT)
                }
            val mode = if (launch.play) GAME_ARGUMENT else EDITOR_ARGUMENT
            return buildList {
                addAll(kept)
                add(mode)
                add("${this@Companion.PROJECT_ARGUMENT}${launch.project}")
            }.toTypedArray()
        }
    }

    private val properties =
        Properties().apply {
            LaunchSettings::class.java.getResourceAsStream(DEFAULT_PROPERTIES)?.use { load(it) }
            args.firstOrNull { it.startsWith(CONFIG_ARGUMENT) }?.substringAfter('=')?.let { config ->
                Files.newBufferedReader(Path.of(config)).use { load(it) }
            }
        }
    val gameMode =
        GAME_ARGUMENT in args ||
            (EDITOR_ARGUMENT !in args && (packagedProject != null || properties.getProperty(MODE_PROPERTY) == GAME_MODE))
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
            .let { it ?: packagedProject }
            ?.let { Path.of(it).toAbsolutePath().normalize() }
    val startupScene: String = properties.getProperty(STARTUP_SCENE_PROPERTY, DEFAULT_STARTUP_SCENE)

    /** Whether the program starts with the project overview, because nothing says what to edit, play or check. */
    val showsOverview = !gameMode && projectPath == null && scenePath == null && !SmokeHarness.requested(args)
    val inputPath = args.firstOrNull { it.startsWith(INPUT_ARGUMENT) }?.substringAfter('=')?.let(Path::of)

    private val fullscreen = flag(args, FULLSCREEN_ARGUMENT, WINDOWED_ARGUMENT)
    private val vsync = flag(args, VSYNC_ARGUMENT, NO_VSYNC_ARGUMENT)
    private val antiAliasing =
        args.firstOrNull { it.startsWith(MSAA_ARGUMENT) }?.substringAfter('=')?.let {
            requireNotNull(it.toIntOrNull()) { "$MSAA_ARGUMENT needs a whole number" }
        }
    private val mouseSensitivity = number(args, SENSITIVITY_ARGUMENT)
    private val masterVolume = number(args, MASTER_VOLUME_ARGUMENT)
    private val effectsVolume = number(args, EFFECTS_VOLUME_ARGUMENT)
    private val musicVolume = number(args, MUSIC_VOLUME_ARGUMENT)

    init {
        // Reject a value outside its range at startup.
        override(UserSettings()).validate()
    }

    /** Puts the settings given on the command line over [settings]. */
    fun override(settings: UserSettings): UserSettings =
        settings.copy(
            fullscreen = fullscreen ?: settings.fullscreen,
            vsync = vsync ?: settings.vsync,
            antiAliasing = antiAliasing ?: settings.antiAliasing,
            mouseSensitivity = mouseSensitivity ?: settings.mouseSensitivity,
            masterVolume = masterVolume ?: settings.masterVolume,
            effectsVolume = effectsVolume ?: settings.effectsVolume,
            musicVolume = musicVolume ?: settings.musicVolume,
        )

    private fun flag(
        args: Array<String>,
        on: String,
        off: String,
    ): Boolean? {
        require(on !in args || off !in args) { "$on and $off exclude each other" }
        return if (on in args) {
            true
        } else if (off in args) {
            false
        } else {
            null
        }
    }

    private fun number(
        args: Array<String>,
        argument: String,
    ): Float? =
        args.firstOrNull { it.startsWith(argument) }?.substringAfter('=')?.let {
            requireNotNull(it.toFloatOrNull()) { "$argument needs a number" }
        }
}
