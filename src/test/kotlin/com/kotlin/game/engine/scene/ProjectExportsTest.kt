package com.kotlin.game.engine.scene

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gameplay.Checkpoint
import com.kotlin.game.engine.gameplay.Door
import com.kotlin.game.engine.graphics.resource.GraphicsResourceFactory
import com.kotlin.game.engine.graphics.resource.MeshData
import com.kotlin.game.engine.graphics.resource.MeshResource
import com.kotlin.game.engine.graphics.resource.SkyboxResource
import com.kotlin.game.engine.graphics.resource.TextureResource
import com.kotlin.game.engine.persistence.ProjectExports
import com.kotlin.game.engine.persistence.ScenePersistence
import com.kotlin.game.engine.testing.player
import com.kotlin.game.engine.testing.puzzle
import com.kotlin.game.engine.testing.update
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
        val scene = SceneFiles.read(reopened.startupScene)
        assertEquals(2, scene.objects.count { it.prefabLink != null && it.name.startsWith("Puzzle room") })
        assertEquals(5, scene.settings!!.objectives.size)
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

            /** Visits every checkpoint in objective order, then the exit, as a player walking the whole game would. */
            fun reachExit() {
                scene.gameObjects.filter { it.component<Checkpoint>() != null }.sortedByDescending { it.transform.position.z }.forEach {
                    scene.player.position.set(it.transform.position.x, 1.8f, it.transform.position.z)
                    scene.update(0f)
                }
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
