package io.github.guenzelsen.ktGameForge.graphics

import io.github.guenzelsen.ktGameForge.graphics.port.RenderScene
import org.joml.Matrix4f
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.pow

/**
 * Backend-neutral light selection and directional shadow projection shared by every renderer.
 *
 * Lights are taken in scene order, capped at [MAX_LIGHTS]; lights with singular world transforms are skipped.
 * The shadow-casting light is the first directional light when scene shadows are enabled.
 */
class SceneLighting private constructor(
    /** Renderable lights in shader order. */
    val lights: List<RenderLight>,
    /** Index into [lights] of the shadow-casting light, or [NO_SHADOW]. */
    val shadowIndex: Int,
    /** Clip transform of the shadow map; identity when [shadowIndex] is [NO_SHADOW]. */
    val lightMatrix: Matrix4f,
) {
    /** One light in world space, with linear color already multiplied by intensity. */
    data class RenderLight(
        val directional: Boolean,
        val position: Vector3f,
        val direction: Vector3f,
        val color: Vector3f,
        val range: Float,
    )

    companion object {
        /** Maximum number of lights a scene shader receives. */
        const val MAX_LIGHTS = 8

        /** Shadow index when no light casts shadows. */
        const val NO_SHADOW = -1

        /** World transforms with a smaller absolute determinant are not rendered. */
        const val MINIMUM_RENDER_DETERMINANT = 1e-8f

        /** Ambient fraction of the albedo that every surface receives. */
        const val AMBIENT = 0.12f

        /** Near plane of the orthographic shadow projection. */
        const val SHADOW_NEAR = 0.1f
        private const val SHADOW_EYE_DISTANCE = 2f
        private const val SHADOW_DEPTH_RANGE = 4f
        private const val VERTICAL_DIRECTION_LIMIT = 0.99f
        private const val SRGB_LINEAR_THRESHOLD = 0.04045f
        private const val SRGB_LINEAR_SLOPE = 12.92f
        private const val SRGB_OFFSET = 0.055f
        private const val SRGB_EXPONENT = 2.4f
        private val LOCAL_FORWARD = Vector3f(0f, 0f, -1f)

        /**
         * Collects lights from [scene].
         *
         * @param zZeroToOne true for clip spaces with depth in [0, 1] (Vulkan), false for [-1, 1] (OpenGL).
         */
        fun collect(
            scene: RenderScene,
            zZeroToOne: Boolean,
        ): SceneLighting {
            val lights =
                scene.lights
                    .mapNotNull { source ->
                        val world = source.world
                        if (abs(world.determinant()) <= MINIMUM_RENDER_DETERMINANT) return@mapNotNull null
                        RenderLight(
                            directional = source.directional,
                            position = world.getTranslation(Vector3f()),
                            direction = world.transformDirection(Vector3f(LOCAL_FORWARD)).normalize(),
                            color = Vector3f(linear(source.color.x), linear(source.color.y), linear(source.color.z)).mul(source.intensity),
                            range = source.range,
                        )
                    }.take(MAX_LIGHTS)
            val shadowIndex = if (scene.settings.shadows) lights.indexOfFirst { it.directional } else NO_SHADOW
            val matrix =
                if (shadowIndex == NO_SHADOW) {
                    Matrix4f()
                } else {
                    shadowMatrix(lights[shadowIndex].direction, scene.settings.shadowExtent, scene.settings.shadowFocus, zZeroToOne)
                }
            return SceneLighting(lights, shadowIndex, matrix)
        }

        /** Orthographic light-space transform centred below the spawn point, covering ±[extent] units. */
        fun shadowMatrix(
            direction: Vector3f,
            extent: Float,
            spawn: List<Float>,
            zZeroToOne: Boolean,
        ): Matrix4f {
            val center = Vector3f(spawn[0], 0f, spawn[2])
            val eye = Vector3f(center).sub(Vector3f(direction).mul(extent * SHADOW_EYE_DISTANCE))
            val up = if (abs(direction.y) > VERTICAL_DIRECTION_LIMIT) Vector3f(0f, 0f, 1f) else Vector3f(0f, 1f, 0f)
            return Matrix4f()
                .setOrtho(-extent, extent, -extent, extent, SHADOW_NEAR, extent * SHADOW_DEPTH_RANGE, zZeroToOne)
                .mul(Matrix4f().lookAt(eye, center, up))
        }

        /** Decodes one sRGB channel to linear light. */
        fun linear(value: Float) =
            if (value <= SRGB_LINEAR_THRESHOLD) {
                value / SRGB_LINEAR_SLOPE
            } else {
                ((value + SRGB_OFFSET) / (1f + SRGB_OFFSET)).pow(SRGB_EXPONENT)
            }
    }
}
