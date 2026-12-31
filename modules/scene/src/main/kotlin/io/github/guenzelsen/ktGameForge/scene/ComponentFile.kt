package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.animation.AnimationClip
import io.github.guenzelsen.ktGameForge.animation.LoopMode
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha

/** Stores serializable settings for a runtime component. */
data class ComponentFile(
    val type: String = ComponentTypes.COLLIDER,
    val body: String = BodyTypes.STATIC,
    val gravity: Boolean = true,
    val layer: Int = 1,
    val mask: Int = -1,
    val center: List<Float> = listOf(0f, 0f, 0f),
    val halfExtents: List<Float> = listOf(0.5f, 0.5f, 0.5f),
    val shape: String = ColliderShapes.BOX,
    val color: List<Float> = listOf(1f, 1f, 1f),
    val intensity: Float = 1f,
    val range: Float = 20f,
    val lightKind: String = LightKinds.POINT,
    val behavior: String = BehaviorTypes.PRESSURE_PLATE,
    val target: String? = null,
    /** Values of the settings a behavior declares, by name; a missing one has its [BehaviorSetting.default]. */
    val custom: Map<String, Any> = emptyMap(),
    val distance: Float = 4f,
    val travel: Float = 3f,
    val texture: String? = null,
    /** Project asset path of a tangent-space normal map, or null. */
    val normalTexture: String? = null,
    val specular: Float = 0.3f,
    val shininess: Float = 32f,
    val alphaMode: AlphaMode = AlphaMode.OPAQUE,
    /** Alpha below which a masked surface is cut away. */
    val alphaCutoff: Float = MaterialAlpha.DEFAULT_CUTOFF,
    /** Scales the texture's alpha of a masked or blended surface. */
    val opacity: Float = 1f,
    val clips: List<AnimationClip> = emptyList(),
    val clip: String = "",
    val loopMode: LoopMode = LoopMode.LOOP,
    val speed: Float = 1f,
    val autoPlay: Boolean = true,
    /** Sound reference of a sound source, or the sound of a door or exit; null selects the behavior's default. */
    val sound: String? = null,
    val volume: Float = 1f,
    /** Whether a sound source repeats. */
    val loop: Boolean = true,
)

/** Hooks run only during simulation. Removal/replacement pairs every creation with destruction. */
