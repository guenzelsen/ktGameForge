package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.Phase
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.Components
import io.github.guenzelsen.ktGameForge.scene.Scene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs

class GameModuleSimulationTest {
    private class TestBehavior(
        config: ComponentFile,
    ) : Behavior(config)

    private class StepCounter(
        private val scene: Scene,
    ) : EngineSystem {
        var steps = 0

        override fun install(scheduler: SystemScheduler) {
            scheduler.on(Phase.GAMEPLAY) { steps++ }
            scene.onCleanup { steps = 0 }
        }
    }

    @Test
    fun `a game's system is stepped, reset on cleanup and stays installed`() {
        val scene = Scene()
        val created = mutableListOf<StepCounter>()
        val game = GameBuilder().apply { system { StepCounter(it).also(created::add) } }.build()
        val simulation = Simulation(scene, game)

        simulation.step(STEP_SECONDS)
        assertEquals(1, created.single().steps)
        scene.cleanup()
        assertEquals(0, created.single().steps)
        simulation.step(STEP_SECONDS)
        assertEquals(1, created.single().steps)
    }

    @Test
    fun `a game's behavior can be named by scene files`() {
        GameBuilder().apply { behavior("testBehavior", ::TestBehavior) }.build().register()

        val component = Components.create(ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = "testBehavior"))

        assertIs<TestBehavior>(component)
    }

    @Test
    fun `a behavior name cannot be taken twice`() {
        val builder = GameBuilder().apply { behavior("own", ::TestBehavior) }

        assertFailsWith<IllegalArgumentException> { builder.behavior("own", ::TestBehavior) }
        assertFailsWith<IllegalArgumentException> { builder.behavior("door", ::TestBehavior) }
    }

    @Test
    fun `several generated modules are rejected by name`() {
        val modules = List(2) { GameBuilder().build() }

        assertFailsWith<IllegalArgumentException> { GeneratedGameModule.single(modules) }
        assertEquals(modules.first(), GeneratedGameModule.single(modules.take(1)))
    }

    @Test
    fun `actions are idle in a simulation without a player`() {
        val scene = Scene()

        assertFalse(scene.actions.isDown(Phase.GAMEPLAY))
    }

    private companion object {
        const val STEP_SECONDS = 1f / 60f
    }
}
