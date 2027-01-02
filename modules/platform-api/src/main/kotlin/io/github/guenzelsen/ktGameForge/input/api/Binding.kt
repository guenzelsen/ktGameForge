package io.github.guenzelsen.ktGameForge.input.api

/**
 * The defaults of one action in a [GameInput] enum: the [label] in the settings menu, either a [key] or a [mouse]
 * button, which the player can change, and optionally a [gamepad] button, which is fixed.
 */
@Target(AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.SOURCE)
annotation class Binding(
    val label: String,
    val key: Key = Key.NONE,
    val mouse: MouseButton = MouseButton.NONE,
    val gamepad: GamepadButton = GamepadButton.NONE,
)
