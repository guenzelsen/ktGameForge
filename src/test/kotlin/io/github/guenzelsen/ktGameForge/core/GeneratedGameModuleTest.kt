package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.core.annotated.AnnotatedControls
import io.github.guenzelsen.ktGameForge.core.annotated.AnnotatedExport
import io.github.guenzelsen.ktGameForge.core.annotated.AnnotatedSpinner
import io.github.guenzelsen.ktGameForge.core.annotated.EarlySystem
import io.github.guenzelsen.ktGameForge.core.annotated.LateSystem
import io.github.guenzelsen.ktGameForge.gameplay.GameplayModule
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton
import io.github.guenzelsen.ktGameForge.scene.BehaviorSetting
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.Components
import io.github.guenzelsen.ktGameForge.scene.GameModule
import io.github.guenzelsen.ktGameForge.scene.Scene
import java.util.ServiceLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame

/** The module the processor generates for the classes in `core.annotated`, found and used as a game's would be. */
class GeneratedGameModuleTest {
    private val module = ServiceLoader.load(GameModule::class.java).single()

    private fun spinner(custom: Map<String, Any>) = Components.create(ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = AnnotatedSpinner.NAME, custom = custom)) as AnnotatedSpinner

    @Test
    fun `settings take their defaults from the properties`() {
        module.register()

        assertEquals(
            setOf(
                BehaviorSetting.number("speed", 90f),
                BehaviorSetting.boolean("clock\"wise$", true),
                BehaviorSetting.text("label", "spin"),
            ),
            Components.settings(AnnotatedSpinner.NAME).toSet(),
        )
    }

    @Test
    fun `a behavior gets the values of its object, or the defaults`() {
        module.register()

        val changed = spinner(mapOf("speed" to 0.1, "clock\"wise$" to false, "label" to "stop"))
        assertEquals(listOf<Any>(0.1f, false, "stop"), listOf(changed.speed, changed.clockwise, changed.label))
        val plain = spinner(emptyMap())
        assertEquals(listOf<Any>(90f, true, "spin"), listOf(plain.speed, plain.clockwise, plain.label))
    }

    @Test
    fun `systems run in their order and get the scene`() {
        val scene = Scene()

        val (early, late) = module.systems(scene)

        assertIs<EarlySystem>(early)
        assertSame(scene, assertIs<LateSystem>(late).scene)
    }

    @Test
    fun `actions keep the order of the enum and are named after the game`() =
        assertEquals(
            listOf(
                AnnotatedControls.BOOST to InputActionDeclaration.key("kt-game-forge/AnnotatedControls.BOOST", "Boost", Key.F, GamepadButton.Y),
                AnnotatedControls.AIM to InputActionDeclaration.mouse("kt-game-forge/AnnotatedControls.AIM", "Aim", MouseButton.RIGHT),
            ),
            module.inputActions.toList(),
        )

    @Test
    fun `a game can add to the generated module but not repeat it`() {
        val builder = GameBuilder().apply { include(module) }
        builder.behavior("handWritten", ::AnnotatedSpinner)

        assertFailsWith<IllegalArgumentException> { builder.behavior(AnnotatedSpinner.NAME, ::AnnotatedSpinner) }
        assertFailsWith<IllegalArgumentException> {
            builder.inputAction(AnnotatedControls.BOOST, InputActionDeclaration.key("other", "Boost", Key.G))
        }
        val game = builder.build()
        assertEquals(setOf(AnnotatedExport.NAME, AnnotatedSpinner.NAME, "handWritten"), game.behaviors.keys)
        assertEquals(module.behaviorSettings[AnnotatedSpinner.NAME], game.behaviorSettings[AnnotatedSpinner.NAME])
        assertEquals(module.inputActions, game.inputActions)
        assertEquals(2, game.systems(Scene()).size)
    }

    @Test
    fun `the built-in names the processor rejects are those of the built-in behaviors`() = assertEquals(GameplayModule.behaviors.keys, BehaviorTypes.BUILT_IN)
}
