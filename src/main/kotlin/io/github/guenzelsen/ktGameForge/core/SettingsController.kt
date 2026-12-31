package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.audio.api.AudioOutput
import io.github.guenzelsen.ktGameForge.audio.api.VolumeGroup
import io.github.guenzelsen.ktGameForge.controls.InputActionNames
import io.github.guenzelsen.ktGameForge.controls.InputActions
import io.github.guenzelsen.ktGameForge.gameplay.BindingRow
import io.github.guenzelsen.ktGameForge.gameplay.SettingsMenuActions
import io.github.guenzelsen.ktGameForge.gameplay.SettingsMenuState
import io.github.guenzelsen.ktGameForge.graphics.port.AntiAliasing
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.math.Camera
import io.github.guenzelsen.ktGameForge.persistence.UserSettings
import io.github.guenzelsen.ktGameForge.platform.api.WindowPort

/**
 * Connects the settings to what they control, and runs the settings menu including key capture.
 *
 * Changes reach the ports in [apply], which runs between frames so the window never changes while one is being drawn.
 *
 * @param fullscreenAllowed false keeps the window as it is, for the editor.
 */
class SettingsController(
    private val session: SettingsSession,
    private val actions: InputActions,
    private val input: InputState,
    private val audio: AudioOutput,
    private val window: WindowPort,
    private val camera: Camera,
    private val antiAliasing: AntiAliasing,
    private val fullscreenAllowed: Boolean,
) {
    private companion object {
        val ACTION_NAMES =
            mapOf(
                InputActionNames.FORWARD to "Move forward",
                InputActionNames.BACK to "Move back",
                InputActionNames.LEFT to "Move left",
                InputActionNames.RIGHT to "Move right",
                InputActionNames.JUMP to "Jump",
                InputActionNames.INTERACT to "Pick up / drop",
                InputActionNames.THROW_BUTTON to "Throw",
            )
    }

    private var applied: UserSettings? = null
    private var capturing: String? = null
    private var locked = false
    private var rejected: String? = null

    private var antiAliasingProblem: String? = null

    /** The sample count in force after the last [apply]; a different one later means the renderer had to lower it. */
    private var activeSamples: Int? = null

    val notice: String? get() = listOfNotNull(antiAliasingProblem, session.notice).joinToString("\n").ifEmpty { null }

    /** Hands changed settings to the window, audio, camera and bindings. */
    fun apply() {
        adoptLoweredAntiAliasing()
        val settings = session.current
        if (settings == applied) return
        audio.setVolume(VolumeGroup.MASTER, settings.masterVolume)
        audio.setVolume(VolumeGroup.EFFECTS, settings.effectsVolume)
        audio.setVolume(VolumeGroup.MUSIC, settings.musicVolume)
        camera.sensitivity = settings.mouseSensitivity
        actions.apply(settings.bindings)
        window.setVsync(settings.vsync)
        applyAntiAliasing(settings.antiAliasing)
        if (fullscreenAllowed) window.setFullscreen(settings.fullscreen)
        applied = session.current
    }

    /** Takes over a count the renderer lowered, so the menu, the setting and the renderer agree. */
    private fun adoptLoweredAntiAliasing() {
        val requested = applied?.antiAliasing ?: return
        val samples = antiAliasing.sampleCount
        if (samples == activeSamples) return
        activeSamples = samples
        antiAliasingProblem = "Anti-aliasing was lowered because the graphics memory is full at this window size."
        session.fallBack({ it.antiAliasing == requested }) { it.copy(antiAliasing = samples) }
    }

    /** A count the device cannot provide is replaced by the one still in use, so it is not tried again on every start. */
    private fun applyAntiAliasing(samples: Int) {
        try {
            antiAliasing.sampleCount = samples
        } catch (error: Exception) {
            antiAliasingProblem = "Anti-aliasing could not be changed: ${error.message}"
            session.fallBack({ it.antiAliasing == samples }) { it.copy(antiAliasing = antiAliasing.sampleCount) }
        }
        activeSamples = antiAliasing.sampleCount
    }

    /**
     * Binds the key or button pressed this frame to the action waiting for one; [cancel] gives up instead. Returns true
     * when a capture was running, so the same press must not also leave the screen.
     */
    fun updateCapture(cancel: Boolean): Boolean {
        val action = capturing
        locked = action != null
        if (action == null) return false
        if (cancel) {
            endCapture()
        } else if (action == InputActionNames.THROW_BUTTON) {
            input.justPressedMouseButton()?.let { bind(action, it) }
        } else {
            input.justPressedKey()?.let { key ->
                if (key in InputActions.RESERVED_KEYS) {
                    rejected = "That key is reserved by the game."
                    endCapture()
                } else {
                    bind(action, key)
                }
            }
        }
        return true
    }

    /** Writes the player's choices and drops a running capture; call when the settings screen or the game closes. */
    fun close() {
        capturing = null
        locked = false
        rejected = null
        session.flush()
    }

    fun menuState(): SettingsMenuState {
        val settings = session.current
        return SettingsMenuState(
            masterVolume = settings.masterVolume,
            effectsVolume = settings.effectsVolume,
            musicVolume = settings.musicVolume,
            mouseSensitivity = settings.mouseSensitivity,
            sensitivityRange = UserSettings.MIN_MOUSE_SENSITIVITY..UserSettings.MAX_MOUSE_SENSITIVITY,
            fullscreen = settings.fullscreen,
            vsync = settings.vsync,
            antiAliasing = antiAliasing.sampleCount,
            sampleCounts = antiAliasing.supportedSampleCounts,
            bindings = ACTION_NAMES.map { (action, name) -> row(action, name) },
            capturing = capturing,
            locked = locked,
            notice = listOfNotNull(rejected, notice).joinToString("\n").ifEmpty { null },
        )
    }

    fun menuActions(back: () -> Unit) =
        SettingsMenuActions(
            setMasterVolume = { value -> session.change { it.copy(masterVolume = value) } },
            setEffectsVolume = { value -> session.change { it.copy(effectsVolume = value) } },
            setMusicVolume = { value -> session.change { it.copy(musicVolume = value) } },
            setMouseSensitivity = { value -> session.change { it.copy(mouseSensitivity = value) } },
            setFullscreen = { value -> session.change { it.copy(fullscreen = value) } },
            setVsync = { value -> session.change { it.copy(vsync = value) } },
            setAntiAliasing = { value ->
                antiAliasingProblem = null
                session.change { it.copy(antiAliasing = value) }
            },
            rebind = {
                capturing = it
                rejected = null
            },
            resetBindings = {
                ACTION_NAMES.keys.forEach(actions::releaseFileBinding)
                session.change { it.copy(bindings = emptyMap()) }
                // Clearing already empty saved bindings changes nothing, so the ports are refreshed regardless.
                applied = null
            },
            back = back,
        )

    private fun row(
        action: String,
        name: String,
    ): BindingRow {
        val others = actions.conflicts(action).map(ACTION_NAMES::getValue)
        return BindingRow(action, name, actions.label(action), others.joinToString().ifEmpty { null })
    }

    private fun bind(
        action: String,
        code: Int,
    ) {
        actions.releaseFileBinding(action)
        session.change { it.copy(bindings = it.bindings + (action to code)) }
        applied = null
        endCapture()
    }

    private fun endCapture() {
        capturing = null
        // The captured press may have been Tab, which also toggles mouse capture.
        input.setCursorMode(false)
    }
}
