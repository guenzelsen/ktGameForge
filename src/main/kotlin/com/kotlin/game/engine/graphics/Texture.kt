package com.kotlin.game.engine.graphics

import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL30
import org.lwjgl.stb.STBImage
import org.lwjgl.system.MemoryStack
import java.nio.ByteBuffer

class Texture(filePath: String) {
    val id: Int

    init {
        id = GL11.glGenTextures()
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id)

        // Set texture wrapping (Repeat image if UV > 1.0)
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT)
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT)
        // Set texture filtering (Pixelated vs Blurry when resizing)
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST)
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST)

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
                    GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, w.get(0), h.get(0),
                    0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, imageBuffer
                )
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D)

                // Free CPU memory (GPU has it now)
                STBImage.stbi_image_free(imageBuffer)
            } else {
                throw RuntimeException("Failed to load texture file: $filePath")
            }
        }
    }

    fun bind() {
        // Activate "Slot 0" and put this texture there
        GL13.glActiveTexture(GL13.GL_TEXTURE0)
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id)
    }

    fun cleanup() = GL11.glDeleteTextures(id)
}
