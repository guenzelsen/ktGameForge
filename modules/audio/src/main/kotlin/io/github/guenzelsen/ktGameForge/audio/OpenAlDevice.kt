package io.github.guenzelsen.ktGameForge.audio

import org.lwjgl.openal.AL
import org.lwjgl.openal.AL10
import org.lwjgl.openal.AL11
import org.lwjgl.openal.ALC
import org.lwjgl.openal.ALC10
import org.lwjgl.openal.EXTDisconnect
import java.nio.ByteBuffer
import java.nio.IntBuffer

/** The default output device and its context, current on the thread that created it. */
internal class OpenAlDevice : AutoCloseable {
    private val device: Long
    private val context: Long
    private val reportsDisconnect: Boolean

    /** False once the device is gone, for example unplugged. Always true when the driver cannot tell. */
    val connected: Boolean
        get() = !reportsDisconnect || ALC10.alcGetInteger(device, EXTDisconnect.ALC_CONNECTED) == ALC10.ALC_TRUE

    init {
        device = ALC10.alcOpenDevice(null as ByteBuffer?)
        check(device != 0L) { "No audio output device could be opened" }
        context = ALC10.alcCreateContext(device, null as IntBuffer?)
        if (context == 0L || !ALC10.alcMakeContextCurrent(context)) {
            release()
            error("The audio device rejected the playback context")
        }
        val capabilities = ALC.createCapabilities(device)
        reportsDisconnect = capabilities.ALC_EXT_disconnect
        AL.createCapabilities(capabilities)
        // Linear so that a sound is silent at its range instead of merely quiet.
        AL10.alDistanceModel(AL11.AL_LINEAR_DISTANCE_CLAMPED)
    }

    private fun release() {
        if (context != 0L) {
            ALC10.alcMakeContextCurrent(0L)
            ALC10.alcDestroyContext(context)
        }
        ALC10.alcCloseDevice(device)
    }

    override fun close() = release()
}
