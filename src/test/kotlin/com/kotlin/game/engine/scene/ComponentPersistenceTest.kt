package com.kotlin.game.engine.scene

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.controls.ObjectInteraction
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gui.EditorSession
import com.kotlin.game.engine.math.Ray
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.testing.StubGraphicsResources
import com.kotlin.game.engine.testing.UnusedGraphicsResources
import com.kotlin.game.engine.testing.simulation
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.*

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
                java.util.UUID
                    .randomUUID()
                    .toString(),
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
            java.util.UUID
                .randomUUID()
                .toString()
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
            """{"version":${SceneFile.CURRENT_VERSION},"objects":[{"id":"${java.util.UUID.randomUUID()}",""" +
                """"components":[{"type":"collider"}]}]}"""
        assertFailsWith<IllegalArgumentException> { SceneFiles.decode(flat) }
    }
}
