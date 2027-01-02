package io.github.guenzelsen.ktGameForge.core.annotated

import io.github.guenzelsen.ktGameForge.input.api.Binding
import io.github.guenzelsen.ktGameForge.input.api.GameInput
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton

@GameInput
internal enum class AnnotatedControls {
    @Binding("Boost", key = Key.F, gamepad = GamepadButton.Y)
    BOOST,

    @Binding("Aim", mouse = MouseButton.RIGHT)
    AIM,
}
