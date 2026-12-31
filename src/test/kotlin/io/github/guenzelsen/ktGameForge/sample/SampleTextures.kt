package io.github.guenzelsen.ktGameForge.sample

import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.sqrt

/** Procedural, seeded base-colour and tangent-space normal textures for the generated sample props and rooms. */
object SampleTextures {
    private const val SIZE = 128
    private const val BRICK_HEIGHT = 32
    private const val BRICK_WIDTH = 64
    private const val MORTAR = 3
    private const val PLANK_HEIGHT = 32
    private const val NORMAL_STRENGTH = 3.0
    private const val BYTE_RANGE = 255.0
    private const val CHANNEL_MASK = 0xff
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val NOISE_SEED = 7L
    private const val BRICK_NOISE = 0.05
    private const val PLANK_NOISE = 0.04
    private const val GRAIN_PERIOD = 6.0
    private const val GRAIN_STRENGTH = 0.03
    private const val MORTAR_HEIGHT = 0.0
    private const val FACE_HEIGHT = 1.0
    private const val ROW_OFFSET_DIVISOR = 2
    private const val BAR_SPACING = 16
    private const val BAR_WIDTH = 5
    private const val RAIL_HEIGHT = 8
    private const val LOW_RAIL = 24
    private const val HIGH_RAIL = 96

    private const val IRON = 0xff4a505a.toInt()
    private val stoneColor = doubleArrayOf(0.62, 0.6, 0.56)
    private val mortarColor = doubleArrayOf(0.32, 0.31, 0.3)
    private val woodColor = doubleArrayOf(0.62, 0.42, 0.22)
    private val seamColor = doubleArrayOf(0.25, 0.15, 0.08)

    /** Brick wall base colour. */
    fun stone(): BufferedImage = colour(::brickHeight, stoneColor, mortarColor, BRICK_NOISE)

    /** Normal map for [stone]. */
    fun stoneNormal(): BufferedImage = normals(::brickHeight)

    /** Wooden plank base colour for crates. */
    fun crate(): BufferedImage = colour(::plankHeight, woodColor, seamColor, PLANK_NOISE)

    /** Normal map for [crate]. */
    fun crateNormal(): BufferedImage = normals(::plankHeight)

    /** An iron railing: upright bars and two rails, fully transparent between them. */
    fun fence(): BufferedImage {
        val image = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val bar = x % BAR_SPACING < BAR_WIDTH
                val rail = y - LOW_RAIL in 0 until RAIL_HEIGHT || y - HIGH_RAIL in 0 until RAIL_HEIGHT
                if (bar || rail) image.setRGB(x, y, IRON)
            }
        }
        return image
    }

    /** Writes [image] as a PNG, replacing an existing file. */
    fun write(
        image: BufferedImage,
        path: Path,
    ) {
        Files.createDirectories(path.parent)
        check(ImageIO.write(image, "png", path.toFile())) { "No PNG writer available" }
    }

    /** 1 on a brick face, 0 in a mortar joint; every second row is shifted by half a brick. */
    private fun brickHeight(
        x: Int,
        y: Int,
    ): Double {
        val row = y / BRICK_HEIGHT
        val shifted = x + if (row % 2 == 0) 0 else BRICK_WIDTH / ROW_OFFSET_DIVISOR
        val joint = (y % BRICK_HEIGHT) < MORTAR || (shifted % BRICK_WIDTH) < MORTAR
        return if (joint) MORTAR_HEIGHT else FACE_HEIGHT
    }

    /** 1 on a plank, 0 in the seam between planks, with a faint wood grain. */
    private fun plankHeight(
        x: Int,
        y: Int,
    ): Double {
        if ((y % PLANK_HEIGHT) < MORTAR) return MORTAR_HEIGHT
        return FACE_HEIGHT - GRAIN_STRENGTH * abs(kotlin.math.sin(x / GRAIN_PERIOD + y / PLANK_HEIGHT))
    }

    private fun colour(
        height: (Int, Int) -> Double,
        face: DoubleArray,
        seam: DoubleArray,
        noiseAmount: Double,
    ): BufferedImage {
        val noise = Random(NOISE_SEED)
        val image = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val mix = height(x, y).coerceIn(0.0, 1.0)
                val jitter = 1.0 + (noise.nextDouble() - 0.5) * 2.0 * noiseAmount
                val rgb = IntArray(3) { c -> (((seam[c] * (1 - mix) + face[c] * mix) * jitter).coerceIn(0.0, 1.0) * BYTE_RANGE).toInt() }
                image.setRGB(x, y, (rgb[0] shl RED_SHIFT) or (rgb[1] shl GREEN_SHIFT) or rgb[2])
            }
        }
        return image
    }

    /** Derives a tangent-space normal map from [height]; image rows run downwards like glTF texture space. */
    private fun normals(height: (Int, Int) -> Double): BufferedImage {
        val image = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB)

        fun sample(
            x: Int,
            y: Int,
        ) = height(Math.floorMod(x, SIZE), Math.floorMod(y, SIZE))
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val dx = (sample(x + 1, y) - sample(x - 1, y)) * NORMAL_STRENGTH
                val dy = (sample(x, y + 1) - sample(x, y - 1)) * NORMAL_STRENGTH
                val length = sqrt(dx * dx + dy * dy + 1.0)
                // Green points up the image, which is towards smaller row numbers.
                val channels =
                    doubleArrayOf(-dx / length, dy / length, 1.0 / length).map {
                        ((it * 0.5 + 0.5) * BYTE_RANGE).toInt() and
                            CHANNEL_MASK
                    }
                image.setRGB(x, y, (channels[0] shl RED_SHIFT) or (channels[1] shl GREEN_SHIFT) or channels[2])
            }
        }
        return image
    }
}
