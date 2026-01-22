package com.kotlin.game.engine

import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE
import org.lwjgl.opengl.GL13.*
import org.lwjgl.stb.STBImage.*
import org.lwjgl.system.MemoryStack
import java.nio.ByteBuffer

class SkyboxTexture(filePaths: List<String>) {
    val id: Int

    init {
        id = glGenTextures()
        glBindTexture(GL_TEXTURE_CUBE_MAP, id)

        MemoryStack.stackPush().use { stack ->
            val w = stack.mallocInt(1)
            val h = stack.mallocInt(1)
            val comp = stack.mallocInt(1)

            // Loop through the 6 files and load them into the specific Cubemap "Face" slots
            // The order MUST be: Right, Left, Top, Bottom, Back, Front
            for (i in 0 until 6) {
                // Skybox images usually shouldn't be flipped, unlike normal textures
                stbi_set_flip_vertically_on_load(false)

                val image: ByteBuffer =
                    stbi_load(filePaths[i], w, h, comp, 4)
                        ?: throw RuntimeException("Failed to load cubemap image: ${filePaths[i]}")

                // GL_TEXTURE_CUBE_MAP_POSITIVE_X is the starting ID. i adds 0..5 to it.
                glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + i,
                    0, GL_RGBA, w.get(0), h.get(0), 0, GL_RGBA, GL_UNSIGNED_BYTE, image)

                stbi_image_free(image)

                // com.kotlin.game.engine.Texture Parameters (Essential for Cubemaps to look smooth at edges)
                glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
                glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
                glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
                glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
                glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE)
            }
        }
    }

    fun bind() {
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_CUBE_MAP, id)
    }
}