package io.github.guenzelsen.ktGameForge.core.annotated

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.scene.GameSystem

@GameSystem(order = -5)
internal class EarlySystem : EngineSystem {
    override fun install(scheduler: SystemScheduler) = Unit
}
