package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gameplay.Checkpoint
import io.github.guenzelsen.ktGameForge.gameplay.Door
import io.github.guenzelsen.ktGameForge.gameplay.Exit
import io.github.guenzelsen.ktGameForge.gameplay.PressurePlate
import io.github.guenzelsen.ktGameForge.math.Ray
import io.github.guenzelsen.ktGameForge.persistence.Prefabs
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.physics.PhysicsSolver
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.puzzle
import io.github.guenzelsen.ktGameForge.testing.simulation
import io.github.guenzelsen.ktGameForge.testing.update
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import kotlin.test.*

class GameplayTest {
    private fun body(
        type: String,
        x: Float = 0f,
    ) = GameObject(null).also {
        it.transform.position.x = x
        it.setComponents(listOf(ComponentFile(type = "collider"), ComponentFile(type = "rigidBody", body = type, gravity = false)))
    }

    @Test fun `lifecycle is once per simulation and pairs destruction on replacement`() {
        val events = mutableListOf<String>()
        val scene = Scene()
        val obj = body("static")
        val component =
            object : Behavior(ComponentFile(type = "behavior")) {
                override fun onCreate(
                    owner: GameObject,
                    scene: Scene,
                ) {
                    events.add("create")
                }

                override fun onUpdate(
                    owner: GameObject,
                    scene: Scene,
                    dt: Float,
                ) {
                    events.add("update")
                }

                override fun onDestroy(
                    owner: GameObject,
                    scene: Scene,
                ) {
                    events.add("destroy")
                }
            }
        obj.components.add(component)
        scene.add(obj)
        scene.update(0f)
        scene.update(0f)
        obj.components.remove(component)
        scene.update(0f)
        scene.cleanup()
        assertEquals(listOf("create", "update", "update", "destroy"), events)
    }

    @Test fun `crate activates plate opens door completes exit and restarts`() {
        val scene = Scene()
        val crate = body("dynamic", 4f)
        val plate = body("trigger")
        val door = body("static", 8f)
        door.components.add(Door(ComponentFile(type = "behavior", behavior = "door", travel = 3f)))
        plate.components.add(PressurePlate(ComponentFile(type = "behavior", target = door.id.toString())))
        val exit = body("trigger", 12f)
        exit.components.add(Exit(ComponentFile(type = "behavior", behavior = "exit")))
        listOf(crate, plate, door, exit).forEach(scene::add)
        scene.update(1f / 60f)
        assertFalse(scene.puzzle.plateActive)
        crate.transform.position.x = 0f
        repeat(120) { scene.update(1f / 60f) }
        assertTrue(scene.puzzle.plateActive)
        assertEquals(3f, door.transform.position.y, 0.001f)
        scene.player.position.set(12f, 1f, 0f)
        scene.update(1f / 60f)
        assertTrue(scene.puzzle.completed)
        crate.transform.position.x = 4f
        scene.update(1f / 60f)
        assertFalse(scene.puzzle.plateActive)
        scene.cleanup()
        assertFalse(scene.puzzle.completed)
    }

    @Test fun `triggers do not block and masks filter overlap events`() {
        val scene = Scene()
        val trigger = body("trigger")
        val crate = body("dynamic")
        scene.add(trigger)
        scene.add(crate)
        assertFalse(scene.simulation.physics.isColliding(crate.colliderBounds()!!, crate))
        crate.component<Collider>()!!.config = ComponentFile(mask = 2)
        assertFalse(PhysicsSolver.layersMatch(trigger, crate))
        assertNull(scene.simulation.physics.raycast(Ray(Vector3f(0f, 0f, 10f), Vector3f(0f, 0f, -1f)), 4f))
    }

    @Test fun `prefabs remap internal behavior links and preserve material components`() {
        val root = body("static")
        val child = body("trigger")
        root.addChild(child)
        child.components.add(PressurePlate(ComponentFile(type = "behavior", target = root.id.toString())))
        root.components.add(MeshRenderer(ComponentFile(type = "meshRenderer", texture = "textures/white.png", specular = 0.7f)))
        val file = SceneFile(objects = listOf(ScenePersistence.captureObject(root)))
        val clone = Prefabs.instantiate(SceneFiles.decode(SceneFiles.encode(file)))
        assertNotEquals(root.id.toString(), clone.id)
        assertEquals(
            clone.id,
            clone.children
                .single()
                .components
                .last()
                .target,
        )
        assertEquals(0.7f, clone.components.last().specular)
    }

    @Test fun `held crate dropped inside a trigger activates without requiring reentry`() {
        val scene = Scene()
        val crate = body("dynamic")
        val plate = body("trigger")
        plate.components.add(PressurePlate(ComponentFile(type = "behavior")))
        scene.add(crate)
        scene.add(plate)
        crate.held = true
        scene.update(0f)
        assertFalse(scene.puzzle.plateActive)
        crate.held = false
        scene.update(0f)
        assertTrue(scene.puzzle.plateActive)
    }

    @Test fun `checkpoint remembers spawn while puzzle reset clears doors`() {
        val scene = Scene()
        val crate = body("dynamic", 4f)
        val plate = body("trigger")
        val door = body("static", 8f)
        door.components.add(Door(ComponentFile(type = "behavior", behavior = BehaviorTypes.DOOR)))
        plate.components.add(PressurePlate(ComponentFile(type = "behavior", target = door.id.toString())))
        val checkpoint = body("trigger", 12f)
        checkpoint.components.add(Checkpoint(ComponentFile(type = "behavior", behavior = BehaviorTypes.CHECKPOINT)))
        listOf(crate, plate, door, checkpoint).forEach(scene::add)
        scene.settings = SceneSettings(objectives = listOf(ObjectiveSettings("Open the gate", door.id.toString())))
        scene.update(0f)
        crate.transform.position.x = 0f
        scene.update(0f)
        assertTrue(door.component<Door>()!!.open)
        scene.player.position.set(12f, 1.8f, 0f)
        scene.update(0f)
        val saved = scene.puzzle.checkpointSpawn
        assertEquals(listOf(12f, 1.8f, 0f), saved)
        scene.cleanup()
        crate.transform.position.x = 4f
        scene.player.position.zero()
        scene.update(0f)
        assertFalse(door.component<Door>()!!.open)
        scene.puzzle.restoreCheckpoint(saved!!, null)
        assertEquals(saved, scene.puzzle.checkpointSpawn)
    }

    @Test fun `doorless last objective still needs the plate or earlier objectives`() {
        val scene = Scene()
        val crate = body("dynamic", 4f)
        val plate = body("trigger")
        plate.components.add(PressurePlate(ComponentFile(type = "behavior")))
        listOf(crate, plate).forEach(scene::add)
        scene.settings = SceneSettings(objectives = listOf(ObjectiveSettings("Place the crate on the plate")))
        scene.update(0f)
        assertFalse(scene.puzzle.canComplete(), "a lone doorless objective must not open the exit")
        crate.transform.position.x = 0f
        scene.update(0f)
        assertTrue(scene.puzzle.canComplete())
    }

    @Test fun `doorless last objective opens the exit once earlier objectives are solved`() {
        val scene = Scene()
        val door = body("static", 8f)
        door.components.add(Door(ComponentFile(type = "behavior", behavior = BehaviorTypes.DOOR)))
        scene.add(door)
        scene.settings =
            SceneSettings(objectives = listOf(ObjectiveSettings("Open the gate", door.id.toString()), ObjectiveSettings("Reach the exit")))
        scene.update(0f)
        assertFalse(scene.puzzle.canComplete())
        door.component<Door>()!!.open = true
        assertTrue(scene.puzzle.canComplete())
    }

    @Test fun `restoring a checkpoint by id picks the right checkpoint among stacked ones`() {
        val scene = Scene()
        val lower =
            body("trigger", 4f).also {
                it.components.add(Checkpoint(ComponentFile(type = "behavior", behavior = BehaviorTypes.CHECKPOINT)))
            }
        val upper =
            body("trigger", 4f).also {
                it.transform.position.y = 6f
                it.components.add(Checkpoint(ComponentFile(type = "behavior", behavior = BehaviorTypes.CHECKPOINT)))
            }
        listOf(lower, upper).forEach(scene::add)
        scene.settings =
            SceneSettings(
                objectives =
                    listOf(
                        ObjectiveSettings("Lower", checkpointId = lower.id.toString()),
                        ObjectiveSettings("Upper", checkpointId = upper.id.toString()),
                        ObjectiveSettings("Exit"),
                    ),
            )
        scene.update(0f)
        scene.puzzle.restoreCheckpoint(listOf(4f, 1.8f, 0f), upper.id.toString())
        assertEquals("Exit", scene.puzzle.objective())
        assertEquals(upper.id.toString(), scene.puzzle.checkpointId)
    }

    @Test fun `one active plate keeps a shared door open`() {
        val scene = Scene()
        val door = body("static", 10f)
        door.components.add(Door(ComponentFile(type = "behavior", behavior = BehaviorTypes.DOOR)))
        val first = body("trigger", 0f)
        val second = body("trigger", 5f)
        listOf(first, second).forEach { it.components.add(PressurePlate(ComponentFile(type = "behavior", target = door.id.toString()))) }
        val crate = body("dynamic", 0f)
        listOf(first, second, door, crate).forEach(scene::add)
        scene.update(0f)
        assertTrue(door.component<Door>()!!.open)
        crate.transform.position.x = 5f
        scene.update(0f)
        assertTrue(door.component<Door>()!!.open)
        crate.transform.position.x = 8f
        scene.update(0f)
        assertFalse(door.component<Door>()!!.open)
    }

    @Test fun `resolved solid contact emits enter and exit`() {
        val scene = Scene()
        val floor = body("static").also { it.transform.position.y = -1f }
        val falling =
            body("dynamic").also {
                it.transform.position.y = 0.1f
                it.component<RigidBody>()!!.config = ComponentFile(type = "rigidBody", body = "dynamic", gravity = true)
            }
        var entered = 0
        var exited = 0
        falling.components.add(
            object : Component(ComponentFile(type = "behavior")) {
                override fun onEnter(
                    owner: GameObject,
                    other: GameObject,
                    scene: Scene,
                ) {
                    entered++
                }

                override fun onExit(
                    owner: GameObject,
                    other: GameObject,
                    scene: Scene,
                ) {
                    exited++
                }
            },
        )
        scene.add(floor)
        scene.add(falling)
        repeat(120) { scene.update(1f / 60f) }
        assertTrue(entered > 0)
        falling.transform.position.x = 10f
        scene.update(1f / 60f)
        assertTrue(exited > 0)
    }
}
