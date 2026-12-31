package io.github.guenzelsen.ktGameForge.controls

import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * Keyboard and mouse bindings. A binding from the `--input` file at [path] wins over one the player saved, which wins
 * over the default.
 */
class InputActions(
    path: Path? = null,
) {
    companion object {
        private const val DEFAULT_INTERACTION_DISTANCE = 4f

        /** Actions bound to a key, in the order menus list them. */
        val KEY_ACTIONS =
            listOf(
                InputActionNames.FORWARD,
                InputActionNames.BACK,
                InputActionNames.LEFT,
                InputActionNames.RIGHT,
                InputActionNames.JUMP,
                InputActionNames.INTERACT,
            )

        /** Keys the game uses itself: Escape leaves screens and Tab toggles mouse capture. */
        val RESERVED_KEYS = setOf(GLFW_KEY_ESCAPE, GLFW_KEY_TAB)

        private val DEFAULTS =
            mapOf(
                InputActionNames.FORWARD to GLFW_KEY_W,
                InputActionNames.BACK to GLFW_KEY_S,
                InputActionNames.LEFT to GLFW_KEY_A,
                InputActionNames.RIGHT to GLFW_KEY_D,
                InputActionNames.JUMP to GLFW_KEY_SPACE,
                InputActionNames.INTERACT to GLFW_KEY_E,
                InputActionNames.THROW_BUTTON to GLFW_MOUSE_BUTTON_1,
            )

        private val FUNCTION_KEY_NAMES = (GLFW_KEY_F1..GLFW_KEY_F25).associateWith { "F${it - GLFW_KEY_F1 + 1}" }

        private val KEY_NAMES =
            FUNCTION_KEY_NAMES +
                mapOf(
                    GLFW_KEY_KP_ENTER to "Keypad Enter",
                    GLFW_KEY_LEFT_SUPER to "Left Super",
                    GLFW_KEY_RIGHT_SUPER to "Right Super",
                    GLFW_KEY_MENU to "Menu",
                    GLFW_KEY_NUM_LOCK to "Num Lock",
                    GLFW_KEY_SCROLL_LOCK to "Scroll Lock",
                    GLFW_KEY_PRINT_SCREEN to "Print Screen",
                    GLFW_KEY_PAUSE to "Pause",
                    GLFW_KEY_SPACE to "Space",
                    GLFW_KEY_ENTER to "Enter",
                    GLFW_KEY_BACKSPACE to "Backspace",
                    GLFW_KEY_DELETE to "Delete",
                    GLFW_KEY_INSERT to "Insert",
                    GLFW_KEY_HOME to "Home",
                    GLFW_KEY_END to "End",
                    GLFW_KEY_PAGE_UP to "Page Up",
                    GLFW_KEY_PAGE_DOWN to "Page Down",
                    GLFW_KEY_UP to "Up",
                    GLFW_KEY_DOWN to "Down",
                    GLFW_KEY_LEFT to "Left",
                    GLFW_KEY_RIGHT to "Right",
                    GLFW_KEY_CAPS_LOCK to "Caps Lock",
                    GLFW_KEY_LEFT_SHIFT to "Left Shift",
                    GLFW_KEY_RIGHT_SHIFT to "Right Shift",
                    GLFW_KEY_LEFT_CONTROL to "Left Ctrl",
                    GLFW_KEY_RIGHT_CONTROL to "Right Ctrl",
                    GLFW_KEY_LEFT_ALT to "Left Alt",
                    GLFW_KEY_RIGHT_ALT to "Right Alt",
                )

        private fun isValid(
            action: String,
            code: Int,
        ) = code in 0..if (action == InputActionNames.THROW_BUTTON) GLFW_MOUSE_BUTTON_LAST else GLFW_KEY_LAST
    }

    private val fileBindings = mutableMapOf<String, Int>()
    private var savedBindings = emptyMap<String, Int>()

    var interactionDistance = DEFAULT_INTERACTION_DISTANCE
        private set

    /** The configured GLFW mouse button that throws the held object. */
    val throwButton get() = key(InputActionNames.THROW_BUTTON)

    init {
        if (path != null) {
            val properties = Properties().apply { Files.newBufferedReader(path).use { load(it) } }
            DEFAULTS.keys.forEach { action ->
                properties.getProperty(action)?.let {
                    val code = it.toInt()
                    require(isValid(action, code)) { "Invalid key for $action" }
                    fileBindings[action] = code
                }
            }
            properties.getProperty(InputActionNames.INTERACTION_DISTANCE)?.let { interactionDistance = it.toFloat() }
        }
        require(interactionDistance.isFinite() && interactionDistance > 0f)
    }

    /** Replaces the player's saved bindings; unknown actions and impossible codes are ignored. */
    fun apply(bindings: Map<String, Int>) {
        savedBindings = bindings.filter { (action, code) -> action in DEFAULTS && isValid(action, code) }
    }

    /** Drops the `--input` binding of [action], so a binding chosen in the menu takes effect. */
    fun releaseFileBinding(action: String) {
        fileBindings.remove(action)
    }

    /** Returns the configured GLFW key or mouse button for an action. */
    fun key(action: String) = fileBindings[action] ?: savedBindings[action] ?: DEFAULTS.getValue(action)

    /** The other key actions that share the key of [action]. */
    fun conflicts(action: String): List<String> = if (action in KEY_ACTIONS) KEY_ACTIONS.filter { it != action && key(it) == key(action) } else emptyList()

    /** Human-readable binding for gameplay prompts and controls. */
    fun label(action: String): String {
        val code = key(action)
        if (action == InputActionNames.THROW_BUTTON) return "Mouse ${code + 1}"
        return KEY_NAMES[code] ?: glfwGetKeyName(code, 0)?.uppercase() ?: "Key $code"
    }

    /** Describes current movement and interaction bindings. */
    fun controls(): String =
        listOf(InputActionNames.FORWARD, InputActionNames.LEFT, InputActionNames.BACK, InputActionNames.RIGHT)
            .joinToString("") { label(it) } +
            " move | Mouse look | ${label(InputActionNames.JUMP)} jump | " +
            "${label(InputActionNames.INTERACT)} pick up/drop | ${label(InputActionNames.THROW_BUTTON)} throw"
}
