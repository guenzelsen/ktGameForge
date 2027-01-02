package io.github.guenzelsen.ktGameForge.input.api

/**
 * Gamepad buttons the engine reacts to, named by their Xbox position, with the [label] shown to players. The triggers
 * count as down past half travel.
 */
enum class GamepadButton(
    val label: String,
) {
    /** No button; never down. */
    NONE(""),
    A("A"),
    B("B"),
    X("X"),
    Y("Y"),
    BACK("Back"),
    START("Start"),
    LEFT_BUMPER("LB"),
    RIGHT_BUMPER("RB"),
    LEFT_TRIGGER("LT"),
    RIGHT_TRIGGER("RT"),
    LEFT_STICK("Left stick"),
    RIGHT_STICK("Right stick"),
    DPAD_UP("D-pad up"),
    DPAD_DOWN("D-pad down"),
    DPAD_LEFT("D-pad left"),
    DPAD_RIGHT("D-pad right"),
}
