package io.github.guenzelsen.ktGameForge.controls

import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
import io.github.guenzelsen.ktGameForge.input.api.InputDevice
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton
import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * Keyboard and mouse bindings of the built-in actions and of [gameActions]. A binding from the `--input` file at [path]
 * wins over one the player saved, which wins over the default.
 */
class InputActions(
    path: Path? = null,
    gameActions: Collection<InputActionDeclaration> = emptyList(),
) {
    companion object {
        private const val DEFAULT_INTERACTION_DISTANCE = 4f

        private val BUILT_IN =
            listOf(
                InputActionDeclaration.key(InputActionNames.FORWARD, "Move forward", Key.W),
                InputActionDeclaration.key(InputActionNames.BACK, "Move back", Key.S),
                InputActionDeclaration.key(InputActionNames.LEFT, "Move left", Key.A),
                InputActionDeclaration.key(InputActionNames.RIGHT, "Move right", Key.D),
                InputActionDeclaration.key(InputActionNames.JUMP, "Jump", Key.SPACE),
                InputActionDeclaration.key(InputActionNames.INTERACT, "Pick up / drop", Key.E),
                InputActionDeclaration.mouse(InputActionNames.THROW_BUTTON, "Throw", MouseButton.LEFT),
            )

        private val RESERVED_CODES = Key.RESERVED.map { it.code }

        /** Whether the engine keeps the key [code] for itself. */
        fun isReserved(code: Int) = code in RESERVED_CODES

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

        /** A saved binding holds no device, so a mouse button must not pass as a key when an action changed its device. */
        private fun isValid(
            action: InputActionDeclaration,
            code: Int,
        ) = when (action.device) {
            InputDevice.KEYBOARD -> code in GLFW_KEY_SPACE..GLFW_KEY_LAST && !isReserved(code)
            InputDevice.MOUSE -> code in 0..GLFW_MOUSE_BUTTON_LAST
        }
    }

    private val games = gameActions.toList()

    /** Every action a player can rebind, in the order menus list them. */
    val declarations: List<InputActionDeclaration> = BUILT_IN + games

    private val byId = declarations.associateBy { it.id }

    private val fileBindings = mutableMapOf<String, Int>()
    private var savedBindings = emptyMap<String, Int>()

    var interactionDistance = DEFAULT_INTERACTION_DISTANCE
        private set

    /** The configured GLFW mouse button that throws the held object. */
    val throwButton get() = key(InputActionNames.THROW_BUTTON)

    init {
        require(byId.size == declarations.size) { "Two input actions have the same ID" }
        if (path != null) {
            val properties = Properties().apply { Files.newBufferedReader(path).use { load(it) } }
            declarations.forEach { action ->
                properties.getProperty(action.id)?.let {
                    val code = it.toInt()
                    require(isValid(action, code)) { "Invalid key for ${action.id}" }
                    fileBindings[action.id] = code
                }
            }
            properties.getProperty(InputActionNames.INTERACTION_DISTANCE)?.let { interactionDistance = it.toFloat() }
        }
        require(interactionDistance.isFinite() && interactionDistance > 0f)
    }

    /** Replaces the player's saved bindings; unknown actions and impossible codes are ignored. */
    fun apply(bindings: Map<String, Int>) {
        savedBindings = bindings.filter { (action, code) -> byId[action]?.let { isValid(it, code) } == true }
    }

    /** Drops the `--input` binding of [action], so a binding chosen in the menu takes effect. */
    fun releaseFileBinding(action: String) {
        fileBindings.remove(action)
    }

    /** Returns the configured GLFW key or mouse button for an action. */
    fun key(action: String) = fileBindings[action] ?: savedBindings[action] ?: byId.getValue(action).code

    /** The other actions that share the key or mouse button of [action]. */
    fun conflicts(action: InputActionDeclaration): List<InputActionDeclaration> = declarations.filter { it != action && it.device == action.device && key(it.id) == key(action.id) }

    /** Human-readable binding for gameplay prompts and controls. */
    fun label(action: String): String {
        val code = key(action)
        if (byId.getValue(action).device == InputDevice.MOUSE) return "Mouse ${code + 1}"
        return KEY_NAMES[code] ?: glfwGetKeyName(code, 0)?.uppercase() ?: "Key $code"
    }

    /** Describes the current bindings, with the game's own actions on a line below the built-in ones. */
    fun controls(): String =
        listOf(InputActionNames.FORWARD, InputActionNames.LEFT, InputActionNames.BACK, InputActionNames.RIGHT)
            .joinToString("") { label(it) } +
            " move | Mouse look | ${label(InputActionNames.JUMP)} jump | " +
            "${label(InputActionNames.INTERACT)} pick up/drop | ${label(InputActionNames.THROW_BUTTON)} throw" +
            if (games.isEmpty()) "" else games.joinToString(" | ", prefix = "\n") { "${label(it.id)} ${it.label}" }

    /** Describes the gamepad buttons of the game's own actions, or is empty when they use none. */
    fun gamepadControls(): String = games.filter { it.gamepad != GamepadButton.NONE }.joinToString { "${it.gamepad.label} ${it.label}" }
}
