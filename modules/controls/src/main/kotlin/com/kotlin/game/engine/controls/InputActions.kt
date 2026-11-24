package com.kotlin.game.engine.controls

import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Loads optional GLFW key and button overrides from a properties file. */
class InputActions(
    path: Path? = null,
) {
    private companion object {
        const val DEFAULT_INTERACTION_DISTANCE = 4f
    }

    private val keys =
        mutableMapOf(
            InputActionNames.FORWARD to GLFW_KEY_W,
            InputActionNames.BACK to GLFW_KEY_S,
            InputActionNames.LEFT to GLFW_KEY_A,
            InputActionNames.RIGHT to GLFW_KEY_D,
            InputActionNames.JUMP to GLFW_KEY_SPACE,
            InputActionNames.INTERACT to GLFW_KEY_E,
        )
    var interactionDistance = DEFAULT_INTERACTION_DISTANCE
        private set
    var throwButton = GLFW_MOUSE_BUTTON_1
        private set

    init {
        if (path != null) {
            val properties = Properties().apply { Files.newBufferedReader(path).use { load(it) } }
            keys.keys.toList().forEach { action ->
                properties.getProperty(action)?.let {
                    keys[action] = it.toInt().also { code -> require(code in 0..GLFW_KEY_LAST) { "Invalid key for $action" } }
                }
            }
            properties.getProperty(InputActionNames.INTERACTION_DISTANCE)?.let { interactionDistance = it.toFloat() }
            properties.getProperty(InputActionNames.THROW_BUTTON)?.let { throwButton = it.toInt() }
        }
        require(interactionDistance.isFinite() && interactionDistance > 0f)
        require(throwButton in 0..GLFW_MOUSE_BUTTON_LAST)
    }

    /** Returns the configured GLFW key for an action. */
    fun key(action: String) = keys.getValue(action)

    /** Human-readable binding for gameplay prompts and controls. */
    fun label(action: String): String {
        val code = key(action)
        return when (code) {
            GLFW_KEY_SPACE -> "Space"
            GLFW_KEY_LEFT_SHIFT -> "Left Shift"
            GLFW_KEY_RIGHT_SHIFT -> "Right Shift"
            else ->
                org.lwjgl.glfw.GLFW
                    .glfwGetKeyName(code, 0)
                    ?.uppercase() ?: "Key $code"
        }
    }

    /** Describes current movement and interaction bindings. */
    fun controls(): String =
        listOf(InputActionNames.FORWARD, InputActionNames.LEFT, InputActionNames.BACK, InputActionNames.RIGHT)
            .joinToString("") { label(it) } +
            " move | Mouse look | ${label(
                InputActionNames.JUMP,
            )} jump | ${label(InputActionNames.INTERACT)} pick up/drop | Mouse ${throwButton + 1} throw"
}
