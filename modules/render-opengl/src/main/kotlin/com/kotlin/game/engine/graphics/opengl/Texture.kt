package com.kotlin.game.engine.graphics.opengl

import com.kotlin.game.engine.graphics.resource.TextureResource
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL11.GL_NEAREST
import org.lwjgl.opengl.GL11.GL_REPEAT
import org.lwjgl.opengl.GL11.GL_RGBA
import org.lwjgl.opengl.GL11.GL_TEXTURE_2D
import org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER
import org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER
import org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S
import org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T
import org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE
import org.lwjgl.opengl.GL13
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

    constructor(filePath: String) {
        id = GL11.glGenTextures()
        GL11.glBindTexture(GL_TEXTURE_2D, id)

        // Set texture wrapping (Repeat image if UV > 1.0)
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT)
        // Set texture filtering (Pixelated vs Blurry when resizing)
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)

        // Load the Image
        MemoryStack.stackPush().use { stack ->
            val w = stack.mallocInt(1)
            val h = stack.mallocInt(1)
            val channels = stack.mallocInt(1)

            // Important: OpenGL expects 0,0 to be Bottom-Left. Images are Top-Left.
            STBImage.stbi_set_flip_vertically_on_load(true)

            // If "src/com.kotlin.game.engine.core.main/resources/texture.png" exists
            val imageBuffer: ByteBuffer? = STBImage.stbi_load(filePath, w, h, channels, 4) // 4 = RGBA

            if (imageBuffer != null) {
                // Upload to GPU
                GL11.glTexImage2D(
                    GL_TEXTURE_2D,
                    0,
                    GL_RGBA,
                    w.get(0),
                    h.get(0),
                    0,
                    GL_RGBA,
                    GL_UNSIGNED_BYTE,
                    imageBuffer,
                )
                GL30.glGenerateMipmap(GL_TEXTURE_2D)

                // Free CPU memory (GPU has it now)
                STBImage.stbi_image_free(imageBuffer)
            } else {
                GL11.glDeleteTextures(id)
                throw RuntimeException("Failed to load texture file: $filePath")
            }
        }
    }

    constructor(r: Int, g: Int, b: Int, a: Int = 255) {
        id = GL30.glGenTextures()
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

    /** Releases resources owned by this instance. */
    override fun close() = GL11.glDeleteTextures(id)
}
