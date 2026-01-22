package com.kotlin.game.engine

import org.lwjgl.opengl.GL30.*
import org.lwjgl.stb.STBImage.*
import org.lwjgl.system.MemoryStack
import java.nio.ByteBuffer

class Texture(filePath: String) {
    val id: Int

    init {
        id = glGenTextures()
        glBindTexture(GL_TEXTURE_2D, id)

        // Set texture wrapping (Repeat image if UV > 1.0)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT)
        // Set texture filtering (Pixelated vs Blurry when resizing)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)

        // Load the Image
        MemoryStack.stackPush().use { stack ->
            val w = stack.mallocInt(1)
            val h = stack.mallocInt(1)
            val channels = stack.mallocInt(1)

            // Important: OpenGL expects 0,0 to be Bottom-Left. Images are Top-Left.
            stbi_set_flip_vertically_on_load(true)

            // If "src/com.kotlin.game.engine.main/resources/texture.png" exists
            val imageBuffer: ByteBuffer? = stbi_load(filePath, w, h, channels, 4) // 4 = RGBA

            if (imageBuffer != null) {
                // Upload to GPU
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w.get(0), h.get(0),
                    0, GL_RGBA, GL_UNSIGNED_BYTE, imageBuffer)
                glGenerateMipmap(GL_TEXTURE_2D)

                // Free CPU memory (GPU has it now)
                stbi_image_free(imageBuffer)
            } else {
                throw RuntimeException("Failed to load texture file: $filePath")
            }
        }
    }

    fun bind() {
        // Activate "Slot 0" and put this texture there
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, id)
    }

    fun cleanup() = glDeleteTextures(id)
}