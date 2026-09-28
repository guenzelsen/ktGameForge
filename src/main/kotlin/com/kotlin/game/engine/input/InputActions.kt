package com.kotlin.game.engine.input

import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Optional --input=actions.properties overrides use GLFW key/button integer codes. */
class InputActions(path: Path? = null) {
    private val keys = mutableMapOf("forward" to GLFW_KEY_W, "back" to GLFW_KEY_S, "left" to GLFW_KEY_A,
        "right" to GLFW_KEY_D, "jump" to GLFW_KEY_SPACE, "interact" to GLFW_KEY_E)
    var interactionDistance = 4f
        private set
    var throwButton = GLFW_MOUSE_BUTTON_1
        private set
    init {
        if (path != null) {
            val properties = Properties().apply { Files.newBufferedReader(path).use { load(it) } }
            keys.keys.toList().forEach { action -> properties.getProperty(action)?.let {
                keys[action] = it.toInt().also { code -> require(code in 0..GLFW_KEY_LAST) { "Invalid key for $action" } }
            } }
            properties.getProperty("interactionDistance")?.let { interactionDistance = it.toFloat() }
            properties.getProperty("throwButton")?.let { throwButton = it.toInt() }
        }
        require(interactionDistance.isFinite() && interactionDistance > 0f)
        require(throwButton in 0..GLFW_MOUSE_BUTTON_LAST)
    }
    fun key(action: String) = keys.getValue(action)
}
