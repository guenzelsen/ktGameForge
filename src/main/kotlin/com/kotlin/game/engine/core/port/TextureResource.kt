package com.kotlin.game.engine.core.port

/** Backend owned image used by a scene material. */
interface TextureResource : AutoCloseable {
    /** Optional backend handle for editor thumbnail drawing. */
    val previewHandle: Long? get() = null
}
