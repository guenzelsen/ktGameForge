package com.kotlin.game.engine.scene

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.document.ComponentReferences
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gameplay.PressurePlate
import com.kotlin.game.engine.gui.EditorSession
import com.kotlin.game.engine.persistence.Prefabs
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.testing.UnusedGraphicsResources
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.util.UUID
import kotlin.test.*

class PrefabsTest {
    private fun id() = UUID.randomUUID().toString()

    private fun source(): SceneFile {
        val doorId = id()
        val plate =
            ObjectFile(
                id = id(),
                name = "Plate",
                components =
                    listOf(
                        ComponentFile(type = ComponentTypes.BEHAVIOR, target = doorId),
                    ),
            )
        val door =
            ObjectFile(
                id = doorId,
                name = "Door",
                components =
                    listOf(
                        ComponentFile(type = ComponentTypes.MESH_RENDERER, color = listOf(1f, 0f, 0f)),
                        ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.DOOR, travel = 3f),
                    ),
            )
        return SceneFile(objects = listOf(ObjectFile(id = id(), name = "Room", children = listOf(plate, door))))
    }

    @Test fun `version three components use typed settings and legacy flat values migrate`() {
        val file = source()
        val json = SceneFiles.encode(file)
        assertTrue(json.contains("\"settings\""))
        assertEquals(file, SceneFiles.decode(json))
        val old = SceneFile(version = 2, objects = file.objects)
        val legacyJson =
            com.google.gson
                .Gson()
                .toJson(old)
        val migrated = SceneFiles.decode(legacyJson)
        assertEquals(
            3f,
            migrated.objects
                .single()
                .children[1]
                .components!!
                .last()
                .travel,
        )
        assertNull(migrated.objects.single().prefabLink)
    }

    @Test fun `two instances retain independent internal references and property overrides`() {
        val firstSource = source()
        val a = Prefabs.instantiate(firstSource, "assets/room.prefab.json")
        val b = Prefabs.instantiate(firstSource, "assets/room.prefab.json")
        val doorA = a.children[1]
        val doorB = b.children[1]
        assertEquals(
            doorA.id,
            a.children[0]
                .components!!
                .single()
                .target,
        )
        assertEquals(
            doorB.id,
            b.children[0]
                .components!!
                .single()
                .target,
        )
        assertNotEquals(doorA.id, doorB.id)

        val overriddenDoor =
            doorA.copy(
                components =
                    doorA.components!!.map {
                        if (it.type == ComponentTypes.MESH_RENDERER) it.copy(color = listOf(0f, 1f, 0f)) else it
                    },
            )
        val editedA = a.copy(children = listOf(a.children[0], overriddenDoor))
        assertTrue(Prefabs.overrides(editedA).any { it.endsWith("/components/meshRenderer/color") })
        val changedSource =
            firstSource.copy(
                objects =
                    listOf(
                        firstSource.objects.single().copy(
                            name = "New room",
                            children =
                                firstSource.objects.single().children.map {
                                    if (it.name == "Door") {
                                        it.copy(
                                            components =
                                                it.components!!.map { c ->
                                                    if (c.type == ComponentTypes.BEHAVIOR) c.copy(travel = 5f) else c
                                                },
                                        )
                                    } else {
                                        it
                                    }
                                },
                        ),
                    ),
            )
        val refreshedA = Prefabs.refresh(editedA, changedSource)
        val refreshedB = Prefabs.refresh(b, changedSource)
        assertEquals("New room", refreshedA.name)
        assertEquals("New room", refreshedB.name)
        assertEquals(
            listOf(0f, 1f, 0f),
            refreshedA.children[1]
                .components!!
                .first()
                .color,
        )
        assertEquals(
            listOf(1f, 0f, 0f),
            refreshedB.children[1]
                .components!!
                .first()
                .color,
        )
        assertEquals(
            5f,
            refreshedA.children[1]
                .components!!
                .last()
                .travel,
        )
        assertEquals(
            5f,
            refreshedB.children[1]
                .components!!
                .last()
                .travel,
        )
        assertEquals(
            doorA.id,
            refreshedA.children[0]
                .components!!
                .single()
                .target,
        )
        assertEquals(
            doorB.id,
            refreshedB.children[0]
                .components!!
                .single()
                .target,
        )
        assertEquals(doorA.id, refreshedA.children[1].id)
        assertEquals(doorB.id, refreshedB.children[1].id)
        assertEquals(refreshedA, SceneFiles.decode(SceneFiles.encode(SceneFile(objects = listOf(refreshedA)))).objects.single())
    }

    @Test fun `revert apply and unpack preserve source identities`() {
        val source = source()
        val instance = Prefabs.instantiate(source, "assets/room.prefab.json")
        val edited = instance.copy(name = "Edited")
        assertEquals("Room", Prefabs.revert(edited, source).name)
        val applied = Prefabs.asSource(edited)
        assertEquals(source.objects.single().id, applied.id)
        assertEquals("Edited", applied.name)
        assertEquals(
            applied.children[1].id,
            applied.children[0]
                .components!!
                .single()
                .target,
        )
        assertNull(Prefabs.unpack(edited).prefabLink)
        assertNull(
            Prefabs
                .unpack(edited)
                .children
                .first()
                .prefabSourceId,
        )
        assertNull(Prefabs.instantiate(source).prefabLink)
    }

    @Test fun `added source objects and components propagate while removed objects disappear`() {
        val original = source()
        val instance = Prefabs.instantiate(original, "assets/room.prefab.json")
        val next =
            original.copy(
                objects =
                    listOf(
                        original.objects.single().copy(
                            children =
                                listOf(
                                    original.objects.single().children[1].copy(
                                        components =
                                            original.objects
                                                .single()
                                                .children[1]
                                                .components!! + ComponentFile(type = ComponentTypes.COLLIDER),
                                    ),
                                    ObjectFile(id = id(), name = "New prop"),
                                ),
                        ),
                    ),
            )
        val refreshed = Prefabs.refresh(instance, next)
        assertEquals(listOf("Door", "New prop"), refreshed.children.map { it.name })
        assertTrue(
            refreshed.children
                .first()
                .components!!
                .any { it.type == ComponentTypes.COLLIDER },
        )
        assertTrue(ComponentReferences.missing(SceneFile(objects = listOf(refreshed))).isEmpty())
    }

    @Test fun `conflicting property edits keep the instance value`() {
        val original = source()
        val instance = Prefabs.instantiate(original, "assets/room.prefab.json").copy(name = "Instance room")
        val revised = original.copy(objects = listOf(original.objects.single().copy(name = "Source room")))
        assertTrue(Prefabs.conflicts(instance, revised).any { it.endsWith("/name") })
        assertEquals("Instance room", Prefabs.refresh(instance, revised).name)
    }

    @Test fun `instance component wins when source adds same component`() {
        val original = source()
        val instance = Prefabs.instantiate(original, "assets/room.prefab.json")
        val local = instance.copy(components = listOf(ComponentFile(type = ComponentTypes.LIGHT, intensity = 4f)))
        val revised =
            original.copy(
                objects =
                    listOf(
                        original.objects.single().copy(
                            components = listOf(ComponentFile(type = ComponentTypes.LIGHT, intensity = 2f)),
                        ),
                    ),
            )
        assertEquals(
            4f,
            Prefabs
                .refresh(local, revised)
                .components!!
                .single()
                .intensity,
        )
    }

    @Test fun `intentional instance child deletion survives source refresh`() {
        val original = source()
        val instance = Prefabs.instantiate(original, "assets/room.prefab.json")
        val edited = instance.copy(children = instance.children.drop(1))
        assertTrue(Prefabs.overrides(edited).any { it.endsWith("/removed") })
        val revised = original.copy(objects = listOf(original.objects.single().copy(name = "Changed")))
        val refreshed = Prefabs.refresh(edited, revised)
        assertEquals(listOf("Door"), refreshed.children.map { it.name })
        assertEquals(2, Prefabs.revert(edited, revised).children.size)
    }

    @Test fun `project prefab link survives relocation and refreshes on reopen`() {
        val first = Files.createTempDirectory("prefab-project")
        val project = ProjectFiles.create(first)
        val source = source()
        val path = first.resolve("assets/room.prefab.json")
        SceneFiles.write(path, source)
        val asset = project.registerPrefab(path)
        val instance = Prefabs.instantiate(source, project.reference(asset))
        SceneFiles.write(project.startupScene, SceneFile(objects = listOf(instance)))
        val moved = Files.createTempDirectory("moved-prefab-project")
        Files.walk(first).use { paths ->
            paths.forEach { old ->
                val target = moved.resolve(first.relativize(old))
                if (Files.isDirectory(old)) Files.createDirectories(target) else Files.copy(old, target)
            }
        }
        val reopened = ProjectFiles.open(moved)
        val changed = source.copy(objects = listOf(source.objects.single().copy(name = "Revised")))
        SceneFiles.write(reopened.resolve(asset.path), changed)
        val issues = mutableListOf<String>()
        val loaded = Prefabs.refreshAvailable(SceneFiles.read(reopened.startupScene), reopened, issues)
        assertEquals("Revised", loaded.objects.single().name)
        assertTrue(issues.isEmpty())
        Files.delete(reopened.resolve(asset.path))
        val missing = Prefabs.refreshAvailable(SceneFiles.read(reopened.startupScene), reopened, issues)
        assertEquals(instance, missing.objects.single())
        assertTrue(issues.any { it.contains("missing") })
    }

    @Test fun `apply to source remaps references between newly added objects`() {
        val instance = Prefabs.instantiate(source(), "assets/room.prefab.json")
        val second = ObjectFile(id = id(), name = "Second")
        val first =
            ObjectFile(
                id = id(),
                name = "First",
                components =
                    listOf(
                        ComponentFile(type = ComponentTypes.BEHAVIOR, target = second.id),
                    ),
            )
        val edited = instance.copy(children = instance.children + first + second)
        val applied = Prefabs.asSource(edited)
        assertEquals(
            applied.children.last().id,
            applied.children[2]
                .components!!
                .single()
                .target,
        )
        assertNotEquals(second.id, applied.children.last().id)
    }

    @Test fun `two linked puzzles keep separate targets through save reopen and play stop`() {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val scene = Scene()
            val editor = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            val template = source()
            editor.create(ScenePersistence.buildObject(Prefabs.instantiate(template, "assets/room.prefab.json"), assets))
            editor.create(ScenePersistence.buildObject(Prefabs.instantiate(template, "assets/room.prefab.json"), assets))
            val document = SceneFiles.decode(SceneFiles.encode(ScenePersistence.capture(scene)))
            ScenePersistence.apply(scene, document, assets)
            editor.reset()
            val firstDoor = scene.gameObjects[0].children[1]
            val secondDoor = scene.gameObjects[1].children[1]
            assertEquals(
                firstDoor.id.toString(),
                scene.gameObjects[0]
                    .children[0]
                    .component<PressurePlate>()!!
                    .config.target,
            )
            assertEquals(
                secondDoor.id.toString(),
                scene.gameObjects[1]
                    .children[0]
                    .component<PressurePlate>()!!
                    .config.target,
            )
            assertNotEquals(firstDoor.id, secondDoor.id)
            editor.play()
            scene.gameObjects[0]
                .children[0]
                .component<PressurePlate>()!!
                .config =
                scene.gameObjects[0]
                    .children[0]
                    .component<PressurePlate>()!!
                    .config
                    .copy(target = secondDoor.id.toString())
            editor.stop()
            assertEquals(
                firstDoor.id.toString(),
                scene.gameObjects[0]
                    .children[0]
                    .component<PressurePlate>()!!
                    .config.target,
            )
            assertEquals(
                secondDoor.id.toString(),
                scene.gameObjects[1]
                    .children[0]
                    .component<PressurePlate>()!!
                    .config.target,
            )
        }
    }

    @Test fun `undo and play stop keep linked prefab edits isolated`() {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val scene = Scene()
            val editor = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            editor.create(ScenePersistence.buildObject(Prefabs.instantiate(source(), "assets/room.prefab.json"), assets))
            editor.markSaved()
            val original = ScenePersistence.capture(scene)
            editor.replaceObjects { if (it.prefabLink != null) it.copy(name = "Override") else it }
            assertEquals("Override", scene.gameObjects.single().name)
            editor.undo()
            assertEquals(original, ScenePersistence.capture(scene))
            editor.redo()
            editor.play()
            scene.gameObjects.single().name = "Simulation"
            editor.stop()
            assertEquals("Override", scene.gameObjects.single().name)
        }
    }
}
