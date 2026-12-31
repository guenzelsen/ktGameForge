package io.github.guenzelsen.ktGameForge.scene

/** Body modes stored in scene files. */
object BodyTypes {
    const val STATIC = "static"
    const val DYNAMIC = "dynamic"
    const val TRIGGER = "trigger"

    /** Scripted mover: pushes and carries dynamic bodies but is never pushed. Requires scene version 4. */
    const val KINEMATIC = "kinematic"
    val ALL = setOf(STATIC, DYNAMIC, TRIGGER, KINEMATIC)
}
