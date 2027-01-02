package io.github.guenzelsen.ktGameForge.core.annotated

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.scene.GameSystem
import io.github.guenzelsen.ktGameForge.scene.Scene

@GameSystem(after = [EarlySystem::class])
internal class LateSystem(
    val scene: Scene,
) : EngineSystem {
    override fun install(scheduler: SystemScheduler) = Unit
}
