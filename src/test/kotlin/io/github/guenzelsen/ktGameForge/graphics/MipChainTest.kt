package io.github.guenzelsen.ktGameForge.graphics

import io.github.guenzelsen.ktGameForge.graphics.resource.MipChain
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class MipChainTest {
    private fun pixels(vararg values: Int) = ByteBuffer.wrap(ByteArray(values.size) { values[it].toByte() })

    private fun unsigned(bytes: ByteArray) = IntArray(bytes.size) { bytes[it].toInt() and 0xff }

    @Test
    fun `levels halve down to one texel, also for odd and non-square sizes`() {
        val levels = MipChain.build(ByteBuffer.wrap(ByteArray(5 * 2 * 4)), 5, 2, srgb = true)
        assertEquals(listOf(5 to 2, 2 to 1, 1 to 1), levels.map { it.width to it.height })
    }

    @Test
    fun `colour is averaged in linear light`() {
        val black = intArrayOf(0, 0, 0, 255)
        val white = intArrayOf(255, 255, 255, 255)
        val levels = MipChain.build(pixels(*black, *white), 2, 1, srgb = true)
        // Half the light of white encodes to 188, not 128.
        assertContentEquals(intArrayOf(188, 188, 188, 255), unsigned(levels.last().pixels))
    }

    @Test
    fun `transparent texels do not tint the edges of cut-outs`() {
        val green = intArrayOf(0, 200, 0, 255)
        val hole = intArrayOf(0, 0, 0, 0)
        val levels = MipChain.build(pixels(*green, *hole), 2, 1, srgb = true, usesAlpha = true)
        // Half covered, raised by a quarter on the first level.
        assertContentEquals(intArrayOf(0, 200, 0, 160), unsigned(levels.last().pixels))
    }

    @Test
    fun `every texel of an odd size counts by its area`() {
        val hole = intArrayOf(0, 0, 0, 0)
        val bar = intArrayOf(255, 255, 255, 255)
        val row = MipChain.build(pixels(*hole, *bar, *hole), 3, 1, srgb = true, usesAlpha = true)
        // A third of the area is 85, raised by a quarter.
        assertEquals(106, unsigned(row.last().pixels)[3])
        val column = MipChain.build(pixels(*hole, *bar, *hole), 1, 3, srgb = true, usesAlpha = true)
        assertEquals(106, unsigned(column.last().pixels)[3])
    }

    @Test
    fun `raised alpha never exceeds the base texels it covers`() {
        val solid = intArrayOf(255, 255, 255, 255)
        val faint = intArrayOf(255, 255, 255, 102)
        val texels = IntArray(0) + solid + solid + solid + solid + faint + faint + faint + faint
        val levels = MipChain.build(pixels(*texels), 8, 1, srgb = true, usesAlpha = true)
        assertEquals(listOf(255, 255, 102, 102), unsigned(levels[1].pixels).filterIndexed { index, _ -> index % 4 == 3 })
        assertEquals(listOf(255, 102), unsigned(levels[2].pixels).filterIndexed { index, _ -> index % 4 == 3 })
    }

    @Test
    fun `alpha of soft textures is only averaged`() {
        val smoke = intArrayOf(255, 255, 255, 100)
        val hole = intArrayOf(255, 255, 255, 0)
        val levels = MipChain.build(pixels(*smoke, *hole), 2, 1, srgb = true, usesAlpha = true)
        assertEquals(50, unsigned(levels.last().pixels)[3])
    }

    @Test
    fun `averaged normals keep unit length`() {
        val left = intArrayOf(37, 128, 218, 255)
        val right = intArrayOf(218, 128, 218, 255)
        val levels = MipChain.build(pixels(*left, *right), 2, 1, srgb = false)
        assertContentEquals(intArrayOf(128, 128, 255, 255), unsigned(levels.last().pixels))
    }

    @Test
    fun `transparent texels take the colour of visible neighbours`() {
        val hole = intArrayOf(0, 0, 0, 0)
        val bar = intArrayOf(74, 80, 90, 255)
        val texels = bar + hole + hole + hole + hole + hole + hole + hole
        val base = MipChain.build(pixels(*texels), 8, 1, srgb = true, usesAlpha = true).first()
        val expected = bar + (1..7).flatMap { listOf(74, 80, 90, 0) }.toIntArray()
        assertContentEquals(expected, unsigned(base.pixels))
    }

    @Test
    fun `ignored alpha does not affect colour`() {
        val red = intArrayOf(255, 0, 0, 0)
        val blue = intArrayOf(0, 0, 255, 255)
        val levels = MipChain.build(pixels(*red, *blue), 2, 1, srgb = true)
        assertContentEquals(red + blue, unsigned(levels.first().pixels))
        assertContentEquals(intArrayOf(188, 0, 188, 128), unsigned(levels.last().pixels))
    }
}
