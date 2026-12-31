package io.github.guenzelsen.ktGameForge.graphics.resource

import java.nio.ByteBuffer
import java.util.stream.IntStream
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Builds mipmaps on the CPU. OpenGL uses this for all textures; Vulkan only where GPU blits do not work: for
 * transparent colour textures, because a blit cannot weight colour by alpha, and for formats the device cannot blit.
 *
 * Colour textures are averaged in linear light. Data textures (normal maps) are averaged and renormalized.
 *
 * For materials that use alpha, colour is weighted by it, and fully transparent texels take the colour of visible ones
 * nearby. This keeps their stored colour, usually black, out of the edges of cut-outs, where samplers mix the two.
 * Averaging also makes thin cut-outs fall below the alpha cutoff, so textures whose visible texels are at least half
 * solid get their alpha raised a little more on every level. It never exceeds the most opaque base texel covered, so an
 * area that is cut away up close stays cut away at a distance.
 */
object MipChain {
    private const val CHANNELS = 4
    private const val COLOR_CHANNELS = 3
    private const val ALPHA = 3
    private const val MAX_BYTE = 255f
    private const val SRGB_LINEAR_LIMIT = 0.04045f
    private const val LINEAR_SRGB_LIMIT = 0.0031308f
    private const val SRGB_SLOPE = 12.92f
    private const val SRGB_OFFSET = 0.055f
    private const val SRGB_GAMMA = 2.4f

    /** Share by which each level raises the alpha of cut-out textures. */
    private const val COVERAGE_BOOST = 0.25f

    /** Alpha from which a texel counts as solid when looking for cut-out textures; allows for lossy sources. */
    private const val SOLID_ALPHA = 230

    private val toLinear =
        FloatArray(256) {
            val value = it / MAX_BYTE
            if (value <= SRGB_LINEAR_LIMIT) value / SRGB_SLOPE else ((value + SRGB_OFFSET) / (1f + SRGB_OFFSET)).pow(SRGB_GAMMA)
        }

    /**
     * Returns all levels from [pixels] (level 0, copied) down to 1×1. [pixels] is read from its position.
     * [usesAlpha] applies to [srgb] textures: without it, texels count for their colour whatever their alpha is.
     */
    fun build(
        pixels: ByteBuffer,
        width: Int,
        height: Int,
        srgb: Boolean,
        usesAlpha: Boolean = false,
    ): List<MipLevel> {
        require(width > 0 && height > 0) { "Textures must have positive dimensions." }
        require(pixels.remaining() == width * height * CHANNELS) { "Texture pixel count does not match its dimensions." }
        val base = ByteArray(pixels.remaining()).also { pixels.duplicate().get(it) }
        val levels = mutableListOf(MipLevel(width, height, base))
        val weighted = srgb && usesAlpha
        val boosted = weighted && isCutOut(base)
        // Averages are always taken from unboosted levels, so the boost does not compound.
        var average = levels.first()
        var peaks = if (boosted) ByteArray(width * height) { base[it * CHANNELS + ALPHA] } else null
        while (average.width > 1 || average.height > 1) {
            val columns = spans(average.width)
            val rows = spans(average.height)
            peaks = peaks?.let { peakAlpha(it, average.width, columns, rows) }
            average = half(average, columns, rows, srgb, weighted)
            levels.add(peaks?.let { raiseAlpha(average, it, levels.size) } ?: average)
        }
        // Coarsest first, so that a colour reaches texels far from any visible one.
        if (weighted) for (level in levels.indices.reversed()) fillTransparent(levels[level], levels.getOrNull(level + 1))
        return levels
    }

    /**
     * Gives fully transparent texels of [level] the average colour of their visible neighbours, or of the matching texel
     * in the [coarser] level if they have none. Textures repeat, so opposite borders are neighbours.
     */
    private fun fillTransparent(
        level: MipLevel,
        coarser: MipLevel?,
    ) {
        val pixels = level.pixels
        forEachRow(level.height) { y ->
            val sum = FloatArray(COLOR_CHANNELS)
            for (x in 0 until level.width) {
                val target = (y * level.width + x) * CHANNELS
                if (pixels[target + ALPHA] != 0.toByte()) continue
                sum.fill(0f)
                var total = 0
                for (dy in -1..1) {
                    val row = Math.floorMod(y + dy, level.height) * level.width
                    for (dx in -1..1) {
                        // Only colours of visible texels are read, and only others are written.
                        val texel = (row + Math.floorMod(x + dx, level.width)) * CHANNELS
                        val alpha = unsigned(pixels[texel + ALPHA])
                        if (alpha == 0) continue
                        total += alpha
                        for (channel in 0 until COLOR_CHANNELS) sum[channel] += toLinear[unsigned(pixels[texel + channel])] * alpha
                    }
                }
                if (total > 0) {
                    for (channel in 0 until COLOR_CHANNELS) pixels[target + channel] = encode(sum[channel] / total)
                } else if (coarser != null) {
                    val column = minOf(x / 2, coarser.width - 1)
                    val source = (minOf(y / 2, coarser.height - 1) * coarser.width + column) * CHANNELS
                    for (channel in 0 until COLOR_CHANNELS) pixels[target + channel] = coarser.pixels[source + channel]
                }
            }
        }
    }

    /** Runs [action] for every row in parallel; it must write to its own row only. */
    private fun forEachRow(
        height: Int,
        action: (Int) -> Unit,
    ) = IntStream.range(0, height).parallel().forEach { action(it) }

    /** Whether at least half of the visible texels are solid; soft textures such as smoke are not. */
    private fun isCutOut(pixels: ByteArray): Boolean {
        var visible = 0
        var solid = 0
        for (index in ALPHA until pixels.size step CHANNELS) {
            val alpha = unsigned(pixels[index])
            if (alpha > 0) visible++
            if (alpha >= SOLID_ALPHA) solid++
        }
        return solid > 0 && solid >= visible - solid
    }

    /** The source texels covered along one axis by an output texel: [weights] of those from [first], summing to 1. */
    private class Span(
        val first: Int,
        val weights: FloatArray,
    )

    /** Splits an axis of [size] texels between those of the next level; an odd size shares texels between neighbours. */
    private fun spans(size: Int): List<Span> {
        val target = maxOf(size / 2, 1)
        return List(target) { index ->
            // In units of 1/target texel, so all bounds are whole numbers.
            val start = index.toLong() * size
            val end = start + size
            val first = (start / target).toInt()
            val last = ((end - 1) / target).toInt()
            Span(
                first,
                FloatArray(last - first + 1) {
                    val texel = (first + it).toLong() * target
                    (minOf(end, texel + target) - maxOf(start, texel)).toFloat() / size
                },
            )
        }
    }

    private fun half(
        source: MipLevel,
        columns: List<Span>,
        rows: List<Span>,
        srgb: Boolean,
        weighted: Boolean,
    ): MipLevel {
        val output = ByteArray(columns.size * rows.size * CHANNELS)
        forEachRow(rows.size) { y ->
            val row = rows[y]
            val sum = FloatArray(CHANNELS)
            var target = y * columns.size * CHANNELS
            for (column in columns) {
                if (srgb) {
                    addColor(source, column, row, sum, weighted)
                    val alpha = sum[ALPHA]
                    // Without any alpha there is nothing to weight by; the colour is filled in later.
                    val total = if (weighted && alpha > 0f) alpha else 1f
                    for (channel in 0 until COLOR_CHANNELS) output[target + channel] = encode(sum[channel] / total)
                    output[target + ALPHA] = alpha.roundToInt().toByte()
                } else {
                    normal(source, column, row, sum, output, target)
                }
                target += CHANNELS
            }
        }
        return MipLevel(columns.size, rows.size, output)
    }

    /** Sums linear colour, multiplied by alpha if [weighted], and alpha over the covered area into [sum]. */
    private fun addColor(
        source: MipLevel,
        column: Span,
        row: Span,
        sum: FloatArray,
        weighted: Boolean,
    ) {
        sum.fill(0f)
        for (y in row.weights.indices) {
            for (x in column.weights.indices) {
                val texel = ((row.first + y) * source.width + column.first + x) * CHANNELS
                val area = row.weights[y] * column.weights[x]
                val alpha = area * unsigned(source.pixels[texel + ALPHA])
                val weight = if (weighted) alpha else area
                for (channel in 0 until COLOR_CHANNELS) {
                    sum[channel] += toLinear[unsigned(source.pixels[texel + channel])] * weight
                }
                sum[ALPHA] += alpha
            }
        }
    }

    private fun normal(
        source: MipLevel,
        column: Span,
        row: Span,
        sum: FloatArray,
        output: ByteArray,
        target: Int,
    ) {
        sum.fill(0f)
        for (y in row.weights.indices) {
            for (x in column.weights.indices) {
                val texel = ((row.first + y) * source.width + column.first + x) * CHANNELS
                val area = row.weights[y] * column.weights[x]
                for (channel in 0 until COLOR_CHANNELS) {
                    sum[channel] += (unsigned(source.pixels[texel + channel]) / MAX_BYTE * 2f - 1f) * area
                }
                sum[ALPHA] += unsigned(source.pixels[texel + ALPHA]) * area
            }
        }
        val length = sqrt(sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2])
        for (channel in 0 until COLOR_CHANNELS) {
            // Opposing normals cancel out; the unperturbed normal is the neutral choice then.
            val value =
                if (length > 0f) {
                    sum[channel] / length
                } else if (channel == 2) {
                    1f
                } else {
                    0f
                }
            output[target + channel] = ((value * 0.5f + 0.5f) * MAX_BYTE).roundToInt().toByte()
        }
        output[target + ALPHA] = sum[ALPHA].roundToInt().toByte()
    }

    /** The highest base alpha in the area of each output texel, from the [peaks] of the level above. */
    private fun peakAlpha(
        peaks: ByteArray,
        width: Int,
        columns: List<Span>,
        rows: List<Span>,
    ): ByteArray {
        val output = ByteArray(columns.size * rows.size)
        var target = 0
        for (row in rows) {
            for (column in columns) {
                var peak = 0
                for (y in row.weights.indices) {
                    for (x in column.weights.indices) {
                        peak = maxOf(peak, unsigned(peaks[(row.first + y) * width + column.first + x]))
                    }
                }
                output[target++] = peak.toByte()
            }
        }
        return output
    }

    /** A copy of [average] with its alpha raised for its [level], up to [peaks]. */
    private fun raiseAlpha(
        average: MipLevel,
        peaks: ByteArray,
        level: Int,
    ): MipLevel {
        val pixels = average.pixels.copyOf()
        for (texel in peaks.indices) {
            val index = texel * CHANNELS + ALPHA
            val raised = (unsigned(pixels[index]) * (1f + level * COVERAGE_BOOST)).roundToInt()
            pixels[index] = minOf(raised, unsigned(peaks[texel])).toByte()
        }
        return MipLevel(average.width, average.height, pixels)
    }

    private fun encode(linear: Float): Byte {
        val value = linear.coerceIn(0f, 1f)
        val srgb =
            if (value <= LINEAR_SRGB_LIMIT) value * SRGB_SLOPE else (1f + SRGB_OFFSET) * value.pow(1f / SRGB_GAMMA) - SRGB_OFFSET
        return (srgb * MAX_BYTE).roundToInt().toByte()
    }

    private fun unsigned(value: Byte): Int = value.toInt() and 0xff
}
