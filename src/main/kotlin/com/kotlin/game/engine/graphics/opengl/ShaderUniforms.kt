package com.kotlin.game.engine.graphics.opengl

/** Uniform names shared by the renderer and shader assets. */
object ShaderUniforms {
    const val MODEL = "uModel"
    const val VIEW = "uView"
    const val PROJECTION = "uProjection"
    const val COLOR = "uColor"
    const val VIEW_POSITION = "uViewPos"
    const val SPECULAR = "uSpecular"
    const val SHININESS = "uShininess"
    const val TEXTURE = "texture1"
    const val SHADOW = "uShadow"
    const val LIGHT_COUNT = "uLightCount"
    const val SHADOW_LIGHT = "uShadowLight"
    const val LIGHT_MATRIX = "uLightMatrix"
    const val SHADOW_BIAS = "uShadowBias"
    const val LIGHT_POSITION = "uLightPosition"
    const val LIGHT_COLOR = "uLightColor"
    const val LIGHT_DIRECTION = "uLightDirection"
    const val LIGHT_RANGE = "uLightRange"
    const val LIGHT_KIND = "uLightKind"
    const val OFFSET = "uOffset"
    const val SKYBOX = "skybox"
}
