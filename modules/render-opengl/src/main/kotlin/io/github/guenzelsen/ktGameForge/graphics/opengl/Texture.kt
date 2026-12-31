package io.github.guenzelsen.ktGameForge.graphics.opengl

import io.github.guenzelsen.ktGameForge.graphics.resource.MipChain
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import org.lwjgl.opengl.EXTTextureSRGBDecode.GL_DECODE_EXT
import org.lwjgl.opengl.EXTTextureSRGBDecode.GL_SKIP_DECODE_EXT
import org.lwjgl.opengl.EXTTextureSRGBDecode.GL_TEXTURE_SRGB_DECODE_EXT
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL11.GL_LINEAR
import org.lwjgl.opengl.GL11.GL_LINEAR_MIPMAP_LINEAR
import org.lwjgl.opengl.GL11.GL_NEAREST
import org.lwjgl.opengl.GL11.GL_REPEAT
import org.lwjgl.opengl.GL11.GL_RGBA
import org.lwjgl.opengl.GL11.GL_TEXTURE_2D
import org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER
import org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER
import org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S
import org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T
import org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL21.GL_SRGB8_ALPHA8
import org.lwjgl.opengl.GL30
import org.lwjgl.stb.STBImage
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

/** Loads and owns an OpenGL texture. */
class Texture : TextureResource {
    companion object {
        // We can't initialize this immediately because OpenGL isn't ready at startup.
        // We will initialize it lazily or manually.
        private var _WHITE: Texture? = null

        val WHITE: Texture
            get() {
                if (_WHITE == null) {
                    _WHITE = Texture(255, 255, 255) // Generate White
                }
                return _WHITE!!
            }

        // Call this when the game closes to clean up the static texture

        /** Releases resources owned by this instance. */
        fun cleanup() {
            _WHITE?.close()
            _WHITE = null
        }
    }

    val id: Int

    private val decodable: Boolean

    /**
     * Loads an image with a full mip chain. [srgb] says whether the texels are colour: those are averaged and, in the
     * scene, filtered in linear light. [usesAlpha] prepares colour for materials that read the alpha.
     */
    constructor(
        filePath: String,
        filter: TextureFilter = TextureFilter.PIXELATED,
        srgb: Boolean = true,
        usesAlpha: Boolean = false,
    ) {
        val levels =
            MemoryStack.stackPush().use { stack ->
                val w = stack.mallocInt(1)
                val h = stack.mallocInt(1)
                val channels = stack.mallocInt(1)

                // Important: OpenGL expects 0,0 to be Bottom-Left. Images are Top-Left.
                STBImage.stbi_set_flip_vertically_on_load(true)
                val image: ByteBuffer =
                    STBImage.stbi_load(filePath, w, h, channels, 4) // 4 = RGBA
                        ?: throw RuntimeException("Failed to load texture file: $filePath")
                try {
                    MipChain.build(image, w.get(0), h.get(0), srgb, usesAlpha)
                } finally {
                    STBImage.stbi_image_free(image)
                }
            }
        id = GL11.glGenTextures()
        GL11.glBindTexture(GL_TEXTURE_2D, id)

        // Set texture wrapping (Repeat image if UV > 1.0)
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT)
        // Distant surfaces blend mip levels; only close-up filtering differs between textures.
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
        GL11.glTexParameteri(
            GL_TEXTURE_2D,
            GL_TEXTURE_MAG_FILTER,
            if (filter == TextureFilter.SMOOTH) GL_LINEAR else GL_NEAREST,
        )
        GL11.glTexParameteri(GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels.lastIndex)
        // Decoding is only on while the scene samples the texture, so editor previews show the stored colours.
        decodable = srgb && GL.getCapabilities().GL_EXT_texture_sRGB_decode
        if (decodable) GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SRGB_DECODE_EXT, GL_SKIP_DECODE_EXT)
        // Without the extension, previews of colour textures look darker.
        val format = if (srgb) GL_SRGB8_ALPHA8 else GL_RGBA
        levels.forEachIndexed { index, level ->
            val pixels = MemoryUtil.memAlloc(level.pixels.size)
            try {
                pixels.put(level.pixels).flip()
                GL11.glTexImage2D(GL_TEXTURE_2D, index, format, level.width, level.height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
            } finally {
                MemoryUtil.memFree(pixels)
            }
        }
    }

    constructor(r: Int, g: Int, b: Int, a: Int = 255) {
        id = GL30.glGenTextures()
        decodable = false
        GL30.glBindTexture(GL_TEXTURE_2D, id)

        // Generate 1 pixel of data
        val buffer = MemoryUtil.memAlloc(4) // 4 bytes (RGBA)
        buffer
            .put(r.toByte())
            .put(g.toByte())
            .put(b.toByte())
            .put(a.toByte())
        buffer.flip()

        GL30.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer)

        // Important: 1x1 textures don't need mipmaps, but need parameters
        GL30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        GL30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT)
        GL30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        GL30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)

        MemoryUtil.memFree(buffer)
    }

    /** Activates this graphics resource for rendering. */
    fun bind() {
        // Activate "Slot 0" and put this texture there
        GL13.glActiveTexture(GL13.GL_TEXTURE0)
        GL11.glBindTexture(GL_TEXTURE_2D, id)
    }

    /** Switches sRGB decoding of the bound texture, which must be this one. */
    fun decodeSrgb(enabled: Boolean) {
        if (decodable) GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SRGB_DECODE_EXT, if (enabled) GL_DECODE_EXT else GL_SKIP_DECODE_EXT)
    }

    /** Releases resources owned by this instance. */
    override fun close() = GL11.glDeleteTextures(id)
}
