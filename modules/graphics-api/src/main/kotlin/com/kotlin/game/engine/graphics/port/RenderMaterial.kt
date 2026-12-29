package com.kotlin.game.engine.graphics.port

import com.kotlin.game.engine.graphics.resource.MaterialAlpha
import org.joml.Vector3f

/** Surface values of one drawn mesh. A null [tint] means the mesh's own colour is used. */
data class RenderMaterial(
    /** sRGB-encoded tint; the shader decodes it. */
    val tint: Vector3f?,
    val specular: Float,
    val shininess: Float,
    val alpha: MaterialAlpha = MaterialAlpha(),
)
