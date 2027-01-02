package io.github.guenzelsen.ktGameForge.input

import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton
import org.lwjgl.glfw.GLFW
import kotlin.test.Test
import kotlin.test.assertEquals

/** The key and button codes that games see without LWJGL are written by hand. */
class KeyCodesTest {
    private fun glfw(name: String) = GLFW::class.java.getField("GLFW_$name").getInt(null)

    @Test
    fun `key codes are GLFW's`() =
        Key.entries.forEach {
            val name = if (it == Key.NONE) "UNKNOWN" else it.name.removePrefix("DIGIT_")
            assertEquals(glfw("KEY_$name"), it.code, it.name)
        }

    @Test
    fun `mouse button codes are GLFW's`() =
        (MouseButton.entries - MouseButton.NONE).forEach {
            assertEquals(glfw("MOUSE_BUTTON_${it.name.removePrefix("BUTTON_")}"), it.code, it.name)
        }
}
