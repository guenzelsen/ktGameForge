package io.github.guenzelsen.ktGameForge.graphics.vulkan

import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import org.joml.Matrix4f
import org.joml.Vector3f

/** One Vulkan mesh, its world transform, and its material for a scene pass. */
internal data class VulkanMeshDraw(
    val mesh: VulkanPrototypeMesh,
    val model: Matrix4f,
    val texture: VulkanPrototypeTexture? = null,
    /** Tangent-space normal map in a UNORM image, or null for vertex normals. */
    val normalTexture: VulkanPrototypeTexture? = null,
    /** sRGB-encoded material tint; the shader decodes it. */
    val tint: Vector3f = Vector3f(1f),
    val specular: Float = DEFAULT_SPECULAR,
    val shininess: Float = DEFAULT_SHININESS,
    val alpha: MaterialAlpha = MaterialAlpha(),
) {
    /** The alpha value of the push constants: the cutoff of a masked surface, negative when blended, else 0. */
    val alphaPush: Float
        get() =
            when (alpha.mode) {
                AlphaMode.OPAQUE -> 0f
                AlphaMode.MASK -> alpha.cutoff
                AlphaMode.BLEND -> BLENDED
            }

    companion object {
        /** Specular strength used when a material does not specify one, matching OpenGL. */
        const val DEFAULT_SPECULAR = 0.3f

        /** Phong exponent used when a material does not specify one, matching OpenGL. */
        const val DEFAULT_SHININESS = 32f

        private const val BLENDED = -1f
    }
}
