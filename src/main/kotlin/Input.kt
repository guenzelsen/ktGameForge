import org.lwjgl.glfw.GLFW.*

object Input {
    private val keys = BooleanArray(GLFW_KEY_LAST + 1)

    fun init(windowHandle: Long) {
        // Register the callback with GLFW
        glfwSetKeyCallback(windowHandle) { window, key, scancode, action, mods ->
            if (key in keys.indices) {
                keys[key] = (action != GLFW_RELEASE)
            }
        }
    }

    fun isKeyPressed(key: Int): Boolean {
        return if (key in keys.indices) keys[key] else false
    }
}