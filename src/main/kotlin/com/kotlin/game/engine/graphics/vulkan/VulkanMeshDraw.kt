package com.kotlin.game.engine.graphics.vulkan

import org.joml.Matrix4f
import org.joml.Vector3f

/** One Vulkan mesh and its world transform for a scene pass. */
internal data class VulkanMeshDraw(
    val mesh: VulkanPrototypeMesh,
    val model: Matrix4f,
    val texture: VulkanPrototypeTexture? = null,
    val tint: Vector3f = Vector3f(1f),
    val lightDirection: Vector3f = Vector3f(0f, -1f, 0f),
    val lightColor: Vector3f = Vector3f(),
    val ambient: Float = 1f,
)
