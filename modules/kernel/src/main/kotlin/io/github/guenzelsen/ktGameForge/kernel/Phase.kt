package io.github.guenzelsen.ktGameForge.kernel

/**
 * Ordered stages of one fixed simulation step. Systems attach their work to the phase they belong to; the
 * scheduler runs the phases in declaration order and, inside a phase, in registration order.
 */
enum class Phase {
    /** Components that joined or left the scene are started or destroyed. */
    LIFECYCLE,

    /** Inputs for the step are prepared, for example the player's movement intent. */
    PRE_PHYSICS,

    /** Bodies move: kinematic carriers, the character, then dynamic bodies. */
    PHYSICS,

    /** Overlap changes found by physics are delivered. */
    CONTACTS,

    /** Rules that depend on the contacts, such as puzzle plates. */
    GAMEPLAY,

    /** Remaining component behavior. */
    BEHAVIOR,

    /** Work that reads the finished step, such as following the player with the camera. */
    POST,
}
