package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gameplay.Door
import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.puzzle
import io.github.guenzelsen.ktGameForge.testing.update
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectExportsTest {
    @TempDir lateinit var temporary: Path

    @Test fun `linked rooms export reopens without source project`() {
        val source = ProjectFiles.open(Path.of("samples/linked-rooms"))
        assertTrue(ProjectExports.validate(source).isEmpty())
        val exported = ProjectExports.export(source, temporary.resolve("portable"))
        val reopened = ProjectFiles.open(exported)
        val levels = reopened.levels.map { SceneFiles.read(reopened.resolve(it)) }
        assertEquals(2, levels[0].objects.count { it.prefabLink != null && it.name.startsWith("Puzzle room") })
        assertEquals(listOf(2, 3), levels.map { it.settings!!.objectives.size })
        assertEquals("Linked Rooms", reopened.title)
        assertTrue(Files.isRegularFile(exported.resolve("game.properties")))
        assertTrue(Files.isRegularFile(exported.resolve("PLAY.txt")))
        assertTrue(ProjectExports.validate(reopened).isEmpty())
    }

    @Test fun `missing model dependency blocks export before writing`() {
        val source = ProjectFiles.open(Path.of("samples/linked-rooms"))
        val copy = temporary.resolve("source")
        ProjectExports.export(source, copy)
        Files.delete(copy.resolve(source.assets.first { it.type == ProjectFiles.MODEL }.path).parent.resolve("textured-panel.mtl"))
        val broken = ProjectFiles.open(copy)
        assertTrue(ProjectExports.validate(broken).any { "textured-panel.mtl" in it })
        assertFalse(Files.exists(temporary.resolve("bad-export")))
        kotlin.test.assertFailsWith<IllegalArgumentException> { ProjectExports.export(broken, temporary.resolve("bad-export")) }
    }

    @Test fun `exported rooms play through checkpoint and restart`() {
        val exported = ProjectExports.export(ProjectFiles.open(Path.of("samples/linked-rooms")), temporary.resolve("playable"))
        AssetManager(
            object : GraphicsResourceFactory {
                override fun createMesh(data: MeshData): MeshResource =
                    object : MeshResource {
                        override val min = Vector3f(-0.5f)
                        override val max = Vector3f(0.5f)
                        override val color = data.color
                        override val importedTexture = data.importedTexture

                        override fun close() {}
                    }

                override fun createTexture(filePath: String): TextureResource =
                    object : TextureResource {
                        override fun close() {}
                    }

                override fun createSkybox(filePaths: List<String>): SkyboxResource = error("No skybox in the sample")
            },
        ).use { assets ->
            assets.project = ProjectFiles.open(exported)
            val file = SceneFiles.read(assets.project!!.startupScene)
            val scene = Scene()
            ScenePersistence.apply(scene, file, assets, refreshPrefabs = true)
            val exit =
                scene.gameObjects
                    .first { it.name == "Final exit" }
                    .transform.position

            fun solveRoom(index: Int) {
                val room = scene.gameObjects.first { it.name == "Puzzle room $index" }
                val crate = room.children.first { it.name == "Puzzle crate" }
                val plate = room.children.first { it.name == "Pressure plate" }
                crate.transform.position.set(plate.transform.position.x, 0.6f, plate.transform.position.z)
                scene.update(0f)
                assertTrue(
                    room.children
                        .first { it.name == "Gate" }
                        .component<Door>()!!
                        .open,
                )
            }

            fun reachExit() {
                scene.player.position.set(exit.x, exit.y, exit.z)
                scene.update(0f)
            }
            solveRoom(1)
            scene.player.position.set(0f, 1.8f, -12f)
            scene.update(0f)
            val checkpoint = scene.puzzle.checkpointSpawn
            val checkpointId = scene.puzzle.checkpointId
            assertEquals(listOf(0f, 1.8f, -12f), checkpoint)
            solveRoom(2)
            reachExit()
            assertTrue(scene.puzzle.completed)
            ScenePersistence.apply(scene, file, assets, refreshPrefabs = true)
            scene.puzzle.restoreCheckpoint(checkpoint!!, checkpointId)
            scene.player.position.set(0f, 1.8f, -12f)
            scene.update(0f)
            assertFalse(scene.puzzle.completed)
            assertEquals("Room 2: place the next crate on its plate.", scene.puzzle.objective())
            solveRoom(2)
            reachExit()
            assertTrue(scene.puzzle.completed)
            scene.cleanup()
        }
    }
}
