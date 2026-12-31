package io.github.guenzelsen.ktGameForge.audio

/** Decoded 16-bit samples, interleaved by channel. */
class PcmSound(
    val samples: ShortArray,
    val channels: Int,
    val sampleRate: Int,
) {
    /** Averages the channels. OpenAL only places mono sounds in space, so positional sources are downmixed. */
    fun mono(): PcmSound {
        if (channels == 1) return this
        val mixed =
            ShortArray(samples.size / channels) { frame ->
                var sum = 0
                for (channel in 0 until channels) sum += samples[frame * channels + channel]
                (sum / channels).toShort()
            }
        return PcmSound(mixed, 1, sampleRate)
    }
}
