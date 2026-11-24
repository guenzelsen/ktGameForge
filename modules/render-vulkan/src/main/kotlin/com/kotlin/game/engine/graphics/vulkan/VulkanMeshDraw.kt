package com.kotlin.game.engine.graphics.vulkan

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
) {
    companion object {
        /** Specular strength used when a material does not specify one, matching OpenGL. */
        const val DEFAULT_SPECULAR = 0.3f

        /** Phong exponent used when a material does not specify one, matching OpenGL. */
        const val DEFAULT_SHININESS = 32f
    }
}
