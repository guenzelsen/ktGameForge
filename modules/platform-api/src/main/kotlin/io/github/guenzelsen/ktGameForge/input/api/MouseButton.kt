package io.github.guenzelsen.ktGameForge.input.api

/** Mouse buttons; [code] is the GLFW button code. */
enum class MouseButton(
    val code: Int,
) {
    /** No button. */
    NONE(-1),
    LEFT(0),
    RIGHT(1),
    MIDDLE(2),
    BUTTON_4(3),
    BUTTON_5(4),
}
