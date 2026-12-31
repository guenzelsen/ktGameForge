package io.github.guenzelsen.ktGameForge.graphics.resource

/** One level of a mip chain as tightly packed RGBA bytes. */
class MipLevel(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
)
