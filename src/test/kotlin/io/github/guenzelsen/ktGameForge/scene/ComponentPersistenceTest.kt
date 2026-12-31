package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.controls.ObjectInteraction
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.testing.StubGraphicsResources
import io.github.guenzelsen.ktGameForge.testing.UnusedGraphicsResources
import io.github.guenzelsen.ktGameForge.testing.simulation
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.*
import kotlin.uuid.Uuid

class ComponentPersistenceTest {
    @Test fun `component edits survive undo redo and play isolation`() {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val scene = Scene()
            val editor = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            val obj = GameObject(null).also { it.components.add(Light()) }
            editor.create(obj)
            editor.edit { obj.component<Light>()!!.config = ComponentFile(type = "light", intensity = 3f, lightKind = "directional") }
            editor.undo()
            assertEquals(
                1f,
                editor.selected!!
                    .component<Light>()!!
                    .config.intensity,
            )
            editor.redo()
            assertEquals(
                3f,
                editor.selected!!
                    .component<Light>()!!
                    .config.intensity,
            )
            val before = ScenePersistence.capture(scene)
            editor.play()
            scene.gameObjects
                .single()
                .components
                .clear()
            editor.stop()
            assertEquals(before, ScenePersistence.capture(scene))
        }
    }

    @Test fun `pickup requires eligibility range and an unobstructed ray`() {
        val scene = Scene()
        val crate =
            GameObject(null).also {
                it.setComponents(listOf(ComponentFile(), ComponentFile(type = "rigidBody", body = "dynamic")))
            }
        scene.add(crate)
        scene.simulation // installs the physics system that answers raycasts
        val interaction = ObjectInteraction(scene, 4f)
        val ray = Ray(Vector3f(0f, 0f, 3f), Vector3f(0f, 0f, -1f))
        assertFalse(interaction.pickUp(ray))
        crate.components.add(Interactable(ComponentFile(type = "interactable", distance = 1f)))
        assertFalse(interaction.pickUp(ray))
        crate.component<Interactable>()!!.config = ComponentFile(type = "interactable", distance = 4f)
        val wall =
            GameObject(null).also {
                it.components.add(Collider())
                it.transform.position.z = 1.5f
            }
        scene.add(wall)
        assertFalse(interaction.pickUp(ray))
        scene.gameObjects.remove(wall)
        assertTrue(interaction.pickUp(ray))
        assertTrue(crate.held)
        interaction.release()
        assertFalse(crate.held)
    }

    @Test fun `invalid component values and unknown behavior fail before scene replacement`() {
        val obj =
            ObjectFile(
                Uuid.random().toString(),
                "Bad",
                components = listOf(ComponentFile(range = -1f)),
            )
        assertFailsWith<IllegalArgumentException> { SceneFiles.validate(SceneFile(objects = listOf(obj))) }
        assertFailsWith<IllegalArgumentException> {
            SceneFiles.validate(
                SceneFile(objects = listOf(obj.copy(components = listOf(ComponentFile(type = "behavior", behavior = "missing"))))),
            )
        }
        assertFailsWith<IllegalArgumentException> { SceneFiles.decode("""{"version":2,"objects":null}""") }
    }

    @Test fun `minimal object documents get safe transform defaults`() {
        val id =
            Uuid.random().toString()
        val file = SceneFiles.decode("""{"version":${SceneFile.CURRENT_VERSION},"objects":[{"id":"$id","name":"Empty"}]}""")
        assertEquals(listOf(1f, 1f, 1f), file.objects.single().scale)
        assertTrue(
            file.objects
                .single()
                .children
                .isEmpty(),
        )
    }

    @Test fun `a new primitive gets a renderer, a fitted collider and a static body`() {
        AssetManager(StubGraphicsResources).use { assets ->
            val cube = ScenePersistence.createPrimitive("Cube", GeometryFile(GeometryTypes.CUBE), assets)
            assertEquals(
                listOf(ComponentTypes.MESH_RENDERER, ComponentTypes.COLLIDER, ComponentTypes.RIGID_BODY),
                cube.components.map { it.config.type },
            )
            assertEquals(BodyTypes.STATIC, cube.component<RigidBody>()!!.config.body)
            assertEquals(listOf(0.5f, 0.5f, 0.5f), cube.component<Collider>()!!.config.halfExtents)
        }
    }

    @Test fun `older scene versions and flat components are rejected`() {
        val older = SceneFile.CURRENT_VERSION - 1
        assertFailsWith<IllegalArgumentException> { SceneFiles.decode("""{"version":$older,"objects":[]}""") }
        val flat =
            """{"version":${SceneFile.CURRENT_VERSION},"objects":[{"id":"${Uuid.random()}",""" +
                """"components":[{"type":"collider"}]}]}"""
        assertFailsWith<IllegalArgumentException> { SceneFiles.decode(flat) }
    }
}
