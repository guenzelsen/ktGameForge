package io.github.guenzelsen.ktGameForge.scene

/** Provides collision mode and gravity settings. */
class RigidBody(
    config: ComponentFile = ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.DYNAMIC),
) : Component(config)
