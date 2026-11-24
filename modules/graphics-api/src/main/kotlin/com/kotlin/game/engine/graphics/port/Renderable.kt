package com.kotlin.game.engine.graphics.port

import com.kotlin.game.engine.graphics.resource.MeshResource
import com.kotlin.game.engine.graphics.resource.TextureResource
import com.kotlin.game.engine.math.AABB
import org.joml.Matrix4f

/** One mesh ready to draw: its world transform, world-space mesh bounds for culling, and its material. */
class Renderable(
    val mesh: MeshResource,
    val texture: TextureResource?,
    /** Local-to-world transform. */
    val model: Matrix4f,
    /** World-space bounds of [mesh]. */
    val bounds: AABB,
    /** Null for geometry drawn without an authored material, such as a selection outline. */
    val material: RenderMaterial?,
    /** Tangent-space normal map, or null for the interpolated vertex normal. */
    val normalTexture: TextureResource? = null,
)
