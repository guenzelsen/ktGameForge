package io.github.guenzelsen.ktGameForge.input

/**
 * State of the keys or buttons with the codes 0 to [lastCode], from press and release events. A press counts for its
 * whole frame, also when the release came before the frame read it. Other codes are ignored and never down.
 */
internal class PressStates(
    lastCode: Int,
) {
    private val down = BooleanArray(lastCode + 1)
    private val pressed = BooleanArray(lastCode + 1)

    /** Takes over an event: [code] is now down or up. */
    fun set(
        code: Int,
        isDown: Boolean,
    ) {
        if (code !in down.indices) return
        // Key repeat reports a held key as down again, which is no new press.
        if (isDown && !down[code]) pressed[code] = true
        down[code] = isDown
    }

    /** Ends the frame, after which its presses are no longer new. */
    fun endFrame() = pressed.fill(false)

    /** Whether [code] is down. */
    fun isDown(code: Int): Boolean = code in down.indices && down[code]

    /** Whether [code] went down this frame. */
    fun isJustPressed(code: Int): Boolean = code in pressed.indices && pressed[code]

    /** The lowest code that went down this frame, or null. */
    fun firstJustPressed(): Int? = pressed.indices.firstOrNull { pressed[it] }
}
