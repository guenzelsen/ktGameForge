package com.kotlin.game.engine.scene

/** Body modes stored in scene files. */
object BodyTypes {
    const val STATIC = "static"
    const val DYNAMIC = "dynamic"
    const val TRIGGER = "trigger"
    val ALL = setOf(STATIC, DYNAMIC, TRIGGER)
}
