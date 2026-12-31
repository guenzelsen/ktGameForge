package io.github.guenzelsen.ktGameForge.graphics.opengl

import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL13
import org.lwjgl.stb.STBImage
import org.lwjgl.system.MemoryStack
import java.nio.ByteBuffer

/** Owns the cubemap used for the scene background. */
class Skybox(
    filePaths: List<String>,
) : SkyboxResource {
    val id: Int

    init {
        id = GL11.glGenTextures()
        GL11.glBindTexture(GL13.GL_TEXTURE_CUBE_MAP, id)

        try {
            MemoryStack.stackPush().use { stack ->
                val w = stack.mallocInt(1)
                val h = stack.mallocInt(1)
                val comp = stack.mallocInt(1)

                // Loop through the 6 files and load them into the specific Cubemap "Face" slots
                // The order MUST be: Right, Left, Top, Bottom, Back, Front
                for (i in 0 until 6) {
                    // Skybox images usually shouldn't be flipped, unlike normal textures
                    STBImage.stbi_set_flip_vertically_on_load(false)

                    val image: ByteBuffer =
                        STBImage.stbi_load(filePaths[i], w, h, comp, 4)
                            ?: throw RuntimeException("Failed to load cubemap image: ${filePaths[i]}")

                    // GL_TEXTURE_CUBE_MAP_POSITIVE_X is the starting ID. i adds 0..5 to it.
                    GL11.glTexImage2D(
                        GL13.GL_TEXTURE_CUBE_MAP_POSITIVE_X + i,
                        0,
                        GL11.GL_RGBA,
                        w.get(0),
                        h.get(0),
                        0,
                        GL11.GL_RGBA,
                        GL11.GL_UNSIGNED_BYTE,
                        image,
                    )

                    STBImage.stbi_image_free(image)

                    // Texture Parameters (Essential for Cubemaps to look smooth at edges)
                    GL11.glTexParameteri(GL13.GL_TEXTURE_CUBE_MAP, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
                    GL11.glTexParameteri(GL13.GL_TEXTURE_CUBE_MAP, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
                    GL11.glTexParameteri(GL13.GL_TEXTURE_CUBE_MAP, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE)
                    GL11.glTexParameteri(GL13.GL_TEXTURE_CUBE_MAP, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE)
                    GL11.glTexParameteri(GL13.GL_TEXTURE_CUBE_MAP, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE)
                }
            }
        } catch (error: Throwable) {
            GL11.glDeleteTextures(id)
            throw error
        }
    }

    /** Activates this graphics resource for rendering. */
    fun bind() {
        GL13.glActiveTexture(GL13.GL_TEXTURE0)
        GL11.glBindTexture(GL13.GL_TEXTURE_CUBE_MAP, id)
    }

    /** Releases resources owned by this instance. */
    override fun close() {
        GL11.glDeleteTextures(id)
    }
}
