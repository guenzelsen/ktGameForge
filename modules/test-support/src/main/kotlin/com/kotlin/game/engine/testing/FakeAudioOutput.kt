package com.kotlin.game.engine.testing

import com.kotlin.game.engine.audio.api.AudioOutput

/** An [AudioOutput] that records requests instead of playing them. */
class FakeAudioOutput : AudioOutput {
    val played = mutableListOf<String>()
    var stops = 0
        private set
    override var error: String? = null

    override fun play(path: String) {
        played.add(path)
    }

    override fun stop() {
        stops++
    }

    override fun close() = Unit
}
