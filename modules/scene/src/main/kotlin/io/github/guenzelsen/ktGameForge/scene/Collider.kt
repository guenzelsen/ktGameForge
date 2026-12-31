package io.github.guenzelsen.ktGameForge.scene

/** Defines local collision bounds. */
class Collider(
    config: ComponentFile = ComponentFile(),
) : Component(config) {
    init {
        require(config.shape in ColliderShapes.ALL) { "Unknown collider shape '${config.shape}'" }
    }
}
