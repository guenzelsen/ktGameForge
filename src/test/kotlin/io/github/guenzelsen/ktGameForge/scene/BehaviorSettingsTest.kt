package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.persistence.Prefabs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.uuid.Uuid

class BehaviorSettingsTest {
    private class Tunable(
        config: ComponentFile,
    ) : Behavior(config) {
        val speed get() = number(SPEED)
        val enabled get() = boolean(ENABLED)
        val label get() = text(LABEL)
    }

    @BeforeTest
    fun register() {
        val settings =
            listOf(
                BehaviorSetting.number(SPEED, DEFAULT_SPEED),
                BehaviorSetting.boolean(ENABLED, true),
                BehaviorSetting.text(LABEL, DEFAULT_LABEL),
            )
        Components.register(NAME, ::Tunable, settings)
        Components.register(OTHER, ::Tunable, listOf(BehaviorSetting.number(SPEED, 1f)))
    }

    private fun behavior(
        vararg custom: Pair<String, Any>,
        name: String = NAME,
    ) = ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = name, custom = mapOf(*custom))

    private fun scene(component: ComponentFile) = SceneFile(objects = listOf(ObjectFile(id = Uuid.random().toString(), name = "Object", components = listOf(component))))

    private fun SceneFile.component() = objects.single().components.single()

    @Test
    fun `a behavior reads stored values and falls back to declared defaults`() {
        val component = Components.create(behavior(SPEED to 0.1, ENABLED to false)) as Tunable

        assertEquals(0.1f, component.speed)
        assertFalse(component.enabled)
        assertEquals(DEFAULT_LABEL, component.label)
    }

    @Test
    fun `settings survive saving and loading`() {
        val component = behavior(SPEED to BehaviorSetting.stored(0.1f), ENABLED to false, LABEL to "left")

        val json = SceneFiles.encode(scene(component))

        assertEquals(component, SceneFiles.decode(json).component())
    }

    @Test
    fun `a behavior without stored values writes none`() {
        assertFalse("custom" in SceneFiles.encode(scene(behavior())))
    }

    @Test
    fun `values that do not match the declaration are rejected`() {
        listOf("unknown" to 1.0, SPEED to "fast", SPEED to Double.NaN, ENABLED to 1.0, LABEL to false).forEach { value ->
            assertFailsWith<IllegalArgumentException>(value.toString()) { SceneFiles.validate(scene(behavior(value))) }
        }
    }

    @Test
    fun `an instance keeps each setting it changed and takes the others from the source`() {
        val source = scene(behavior(SPEED to 10.0, LABEL to "old"))
        val linked = Prefabs.instantiate(source, "prefabs/tunable.prefab.json")
        val instance = linked.copy(components = listOf(behavior(SPEED to 20.0, LABEL to "old")))
        val revised = source.copy(objects = listOf(source.objects.single().copy(components = listOf(behavior(SPEED to 30.0, ENABLED to false)))))

        val path = "${linked.prefabSourceId}/components/behavior/custom/$SPEED"
        assertEquals(listOf(path), Prefabs.overrides(instance))
        assertEquals(listOf(path), Prefabs.conflicts(instance, revised))
        assertEquals(
            behavior(SPEED to 20.0, ENABLED to false),
            Prefabs.refresh(instance, revised).components.single(),
        )
    }

    @Test
    fun `an instance can override a setting back to its default`() {
        val source = scene(behavior(SPEED to 10.0))
        val instance = Prefabs.instantiate(source, "prefabs/tunable.prefab.json").copy(components = listOf(behavior()))

        assertEquals(behavior(), Prefabs.refresh(instance, source).components.single())
    }

    @Test
    fun `settings of another behavior are dropped when either side switches`() {
        val source = scene(behavior(SPEED to 10.0))
        val linked = Prefabs.instantiate(source, "prefabs/tunable.prefab.json")
        val switched = scene(behavior(name = OTHER)).objects.single().copy(id = source.objects.single().id)
        val override = linked.copy(components = listOf(behavior(SPEED to 20.0)))

        assertEquals(
            behavior(name = OTHER),
            Prefabs.refresh(override, SceneFile(objects = listOf(switched))).components.single(),
        )

        val own = behavior(SPEED to 5.0, name = OTHER)
        assertEquals(own, Prefabs.refresh(linked.copy(components = listOf(own)), source).components.single())
    }

    @Test
    fun `a behavior that cannot be created without an object is named in the error`() {
        val error =
            assertFailsWith<IllegalArgumentException> {
                BehaviorSetting.fromDefaults("needy", { config -> Tunable(config).also { requireNotNull(config.target) { "no target" } } }) { emptyList() }
            }

        assertContains(error.message.orEmpty(), "'needy': no target")
    }

    private companion object {
        const val NAME = "tunable"
        const val OTHER = "otherTunable"
        const val SPEED = "speed"
        const val ENABLED = "enabled"
        const val LABEL = "label"
        const val DEFAULT_SPEED = 90f
        const val DEFAULT_LABEL = "spin"
    }
}
