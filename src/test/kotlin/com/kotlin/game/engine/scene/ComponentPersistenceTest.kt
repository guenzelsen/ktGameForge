package com.kotlin.game.engine.scene

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.controls.ObjectInteraction
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gui.EditorSession
import com.kotlin.game.engine.math.Ray
import com.kotlin.game.engine.persistence.ScenePersistence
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
        val file = SceneFiles.decode("""{"version":2,"objects":[{"id":"$id","name":"Empty"}]}""")
        assertEquals(listOf(1f, 1f, 1f), file.objects.single().scale)
        assertTrue(
            file.objects
                .single()
                .children
                .isEmpty(),
        )
    }

    @Test fun `legacy gravity migrates to rigid body while components remain authoritative`() {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val legacy =
                ObjectFile(
                    id =
                        java.util.UUID
                            .randomUUID()
                            .toString(),
                    useGravity = true,
                )
            val migrated = ScenePersistence.buildObject(legacy, assets)
            val body = migrated.component<RigidBody>()!!.config
            assertEquals(BodyTypes.DYNAMIC, body.body)
            assertTrue(body.gravity)

            val modern = legacy.copy(components = listOf(ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.STATIC)))
            val loaded = ScenePersistence.buildObject(modern, assets)
            assertEquals(BodyTypes.STATIC, loaded.component<RigidBody>()!!.config.body)
            assertFalse(ScenePersistence.captureObject(loaded).useGravity)
        }
    }

    @Test fun `kinematic bodies need scene version 4 and older files still load`() {
        val kinematic =
            ObjectFile(
                java.util.UUID
                    .randomUUID()
                    .toString(),
                "Mover",
                components = listOf(ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.KINEMATIC)),
            )
        SceneFiles.validate(SceneFile(objects = listOf(kinematic)))
        assertFailsWith<IllegalArgumentException> { SceneFiles.validate(SceneFile(version = 3, objects = listOf(kinematic))) }
        val legacy =
            ObjectFile(
                java.util.UUID
                    .randomUUID()
                    .toString(),
                "Door",
                components = listOf(ComponentFile(type = ComponentTypes.RIGID_BODY, body = BodyTypes.STATIC)),
            )
        SceneFiles.validate(SceneFile(version = 3, objects = listOf(legacy)))
        val roundTrip = SceneFiles.decode(SceneFiles.encode(SceneFile(objects = listOf(kinematic))))
        assertEquals(
            BodyTypes.KINEMATIC,
            roundTrip.objects
                .single()
                .components!!
                .single()
                .body,
        )
        assertEquals(SceneFile.CURRENT_VERSION, roundTrip.version)
    }
}
