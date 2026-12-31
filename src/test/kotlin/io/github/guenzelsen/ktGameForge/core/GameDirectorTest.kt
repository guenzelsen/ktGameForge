package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.Project
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.gameplay.GameFlow
import io.github.guenzelsen.ktGameForge.gameplay.GameScreen
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.persistence.GameSaves
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import io.github.guenzelsen.ktGameForge.persistence.SaveGame
import io.github.guenzelsen.ktGameForge.persistence.SaveLoad
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.StubGraphicsResources
import io.github.guenzelsen.ktGameForge.testing.player
import io.github.guenzelsen.ktGameForge.testing.puzzle
import io.github.guenzelsen.ktGameForge.testing.update
import org.joml.Vector3f
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Drives the exported sample through its levels the way the game's menus do, with saves in a temporary folder. */
class GameDirectorTest {
    @TempDir lateinit var temporary: Path

    private val project: Project by lazy {
        val source = ProjectFiles.open(Path.of("samples/linked-rooms"))
        ProjectFiles.open(ProjectExports.export(source, temporary.resolve("game")))
    }
    private val saves by lazy { GameSaves(temporary.resolve("saves")) }

    private var now = 0L

    /** A file where the saves folder belongs makes every write fail until it is deleted. */
    private fun blockSaves(): Path = Files.writeString(temporary.resolve("saves"), "")

    private fun saved() = (saves.load(project.id) as? SaveLoad.Found)?.save

    /** One launch of the game: a fresh scene showing the first level behind the title screen. */
    private inner class Launch(
        val assets: AssetManager,
    ) {
        val scene = Scene()
        private val session = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
        val director: GameDirector

        init {
            assets.project = project
            ScenePersistence.apply(scene, SceneFiles.read(project.resolve(project.levels.first())), assets, refreshPrefabs = true)
            session.reset()
            session.play()
            val switcher = LevelSwitcher(session, scene, assets) {}
            director =
                GameDirector(
                    GameFlow(),
                    project.levels,
                    saves,
                    project.id,
                    loadLevel = { switcher.load(project.resolve(it)) },
                    restartScene = {
                        session.stop()
                        session.play()
                    },
                    status = { scene.puzzle },
                    teleport = { scene.player.teleport(Vector3f(it[0], it[1], it[2])) },
                    nanoTime = { now },
                )
        }

        /** One frame of the application: queued changes, a step, then the screens. */
        fun frame(escapePressed: Boolean = false) {
            director.applyPending()
            assertEquals(RunMode.PLAY, session.mode)
            if (director.flow.running) scene.update(0f)
            director.update(escapePressed, completed = scene.puzzle.completed)
        }

        fun standAt(name: String) {
            moveTo(name)
            frame()
        }

        fun moveTo(name: String) {
            val position =
                scene
                    .objects()
                    .first { it.name == name }
                    .transform.position
            scene.player.position.set(position.x, position.y + 0.8f, position.z)
        }

        fun finishFirstLevel(escapeAtExit: Boolean = false) {
            for (index in 1..2) {
                val room = scene.objects().first { it.name == "Puzzle room $index" }
                val plate = room.children.first { it.name == "Pressure plate" }
                room.children
                    .first { it.name == "Puzzle crate" }
                    .transform.position
                    .set(plate.transform.position.x, 0.6f, plate.transform.position.z)
                frame()
                if (index == 1) standAt("Midpoint checkpoint")
            }
            moveTo("Final exit")
            frame(escapeAtExit)
        }

        fun has(name: String) = scene.objects().any { it.name == name }
    }

    private fun launch(block: Launch.() -> Unit) = AssetManager(StubGraphicsResources).use { Launch(it).block() }

    @Test fun `finishing a level saves the next one and restarting stays there`() =
        launch {
            director.newGame()
            frame()
            assertEquals(SaveGame(project.levels[0]), saved())
            finishFirstLevel()
            assertEquals(GameScreen.LEVEL_COMPLETE, director.flow.screen)
            assertEquals(SaveGame(project.levels[1]), saved())
            director.nextLevel()
            frame()
            assertTrue(has("Room 3 gate"))
            director.restartLevel()
            frame()
            assertTrue(has("Room 3 gate"), "restart went back to an earlier level")
        }

    @Test fun `continue resumes the saved level and checkpoint`() {
        launch {
            director.newGame()
            frame()
            finishFirstLevel()
            director.nextLevel()
            frame()
            standAt("Room 3 checkpoint")
        }
        launch {
            assertTrue(director.hasSave)
            director.continueGame()
            frame()
            assertTrue(has("Room 3 gate"))
            assertNotNull(scene.puzzle.checkpointId)
            assertTrue(scene.puzzle.objective().startsWith("Room 4"), scene.puzzle.objective())
            assertEquals(-50.5f, scene.player.position.z, 0.1f)
            director.restartCheckpoint()
            frame()
            assertEquals(-50.5f, scene.player.position.z, 0.1f)
        }
    }

    @Test fun `finishing the last level removes the save`() =
        launch {
            director.newGame()
            frame()
            finishFirstLevel()
            director.nextLevel()
            frame()
            standAt("Room 3 checkpoint")
            standAt("Room 4 checkpoint")
            standAt("Final exit")
            assertEquals(GameScreen.COMPLETE, director.flow.screen)
            assertEquals(SaveLoad.Missing, saves.load(project.id))
        }

    @Test fun `a new game asks before replacing a save`() {
        saves.write(project.id, SaveGame(project.levels[1]))
        launch {
            director.newGame()
            assertEquals(GameScreen.CONFIRM_NEW_GAME, director.flow.screen)
            director.flow.cancelNewGame()
            frame()
            assertEquals(SaveGame(project.levels[1]), saved())
            director.newGame()
            director.startNewGame()
            frame()
            assertEquals(SaveGame(project.levels[0]), saved())
        }
    }

    @Test fun `a damaged save is reported and replaced only by a new game`() {
        Files.createDirectories(temporary.resolve("saves"))
        val file = temporary.resolve("saves/${project.id}.json")
        Files.writeString(file, "broken")
        launch {
            assertNotNull(director.notice)
            assertEquals(false, director.hasSave)
            frame()
            assertEquals("broken", Files.readString(file))
            director.newGame()
            frame()
            assertEquals(SaveGame(project.levels[0]), saved())
        }
    }

    @Test fun `a missing level starts the game from the first one`() {
        saves.write(project.id, SaveGame("scenes/removed.scene.json", "gone"))
        launch {
            director.continueGame()
            frame()
            assertTrue(has("Puzzle room 1"))
            assertNotNull(director.notice)
            assertEquals(SaveGame(project.levels[0]), saved())
        }
    }

    @Test fun `a missing checkpoint starts the saved level from its beginning`() {
        saves.write(project.id, SaveGame(project.levels[1], "00000000-0000-0000-0000-000000000000"))
        launch {
            director.continueGame()
            frame()
            assertTrue(has("Room 3 gate"))
            assertNotNull(director.notice)
            assertEquals(SaveGame(project.levels[1]), saved())
        }
    }

    /** Plays to the second level and its first checkpoint. */
    private fun Launch.reachSecondLevelCheckpoint() {
        director.newGame()
        frame()
        finishFirstLevel()
        director.nextLevel()
        frame()
        standAt("Room 3 checkpoint")
    }

    @Test fun `a level whose assets cannot be loaded leaves the running level and its progress alone`() =
        launch {
            reachSecondLevelCheckpoint()
            val checkpoint = assertNotNull(scene.puzzle.checkpointId)
            val first = project.resolve(project.levels[0])
            // The stub graphics cannot create a skybox, so this scene parses but fails to load.
            SceneFiles.write(first, SceneFiles.read(first).copy(skybox = List(6) { "skybox/$it.png" }))
            val objects = scene.gameObjects.toList()
            director.startNewGame()
            frame()
            assertNotNull(director.notice)
            assertEquals(objects, scene.gameObjects.toList())
            assertEquals(checkpoint, scene.puzzle.checkpointId)
            assertEquals(SaveGame(project.levels[1], checkpoint), saved())
        }

    @Test fun `pausing in the frame that reports completion still saves the next level`() =
        launch {
            director.newGame()
            frame()
            finishFirstLevel(escapeAtExit = true)
            assertEquals(GameScreen.LEVEL_COMPLETE, director.flow.screen)
            director.close(completed = true)
            assertEquals(SaveGame(project.levels[1]), saved())
        }

    @Test fun `a level error is dismissed by carrying on`() =
        launch {
            reachSecondLevelCheckpoint()
            Files.writeString(project.resolve(project.levels[0]), "not a scene")

            fun failNewGame() {
                director.update(escapePressed = true, completed = false)
                director.newGame()
                director.startNewGame()
                frame()
                assertEquals(GameScreen.CONFIRM_NEW_GAME, director.flow.screen)
                assertNotNull(director.notice)
            }
            failNewGame()
            director.cancelNewGame()
            assertNull(director.notice)
            director.resume()
            failNewGame()
            director.update(escapePressed = true, completed = false)
            assertEquals(GameScreen.PAUSED, director.flow.screen)
            assertNull(director.notice)
            director.resume()
            failNewGame()
            director.restartCheckpoint()
            frame()
            assertNull(director.notice)
            failNewGame()
            director.restartLevel()
            frame()
            assertNull(director.notice)
        }

    @Test fun `a failed write is retried after a delay`() {
        val blocker = blockSaves()
        launch {
            director.newGame()
            frame()
            assertNotNull(director.notice)
            Files.delete(blocker)
            frame()
            assertNull(saved(), "retried without waiting")
            now += RETRY_WAIT
            frame()
            assertEquals(SaveGame(project.levels[0]), saved())
            assertNull(director.notice)
        }
    }

    @Test fun `closing retries a failed write at once`() {
        val blocker = blockSaves()
        launch {
            director.newGame()
            frame()
            Files.delete(blocker)
            director.close(completed = false)
            assertEquals(SaveGame(project.levels[0]), saved())
        }
    }

    @Test fun `a checkpoint reached in the step before pausing is saved`() =
        launch {
            director.newGame()
            frame()
            moveTo("Midpoint checkpoint")
            scene.update(0f)
            director.update(escapePressed = true, completed = false)
            assertEquals(GameScreen.PAUSED, director.flow.screen)
            assertEquals(SaveGame(project.levels[0], assertNotNull(scene.puzzle.checkpointId)), saved())
        }

    @Test fun `a checkpoint reached in the step before closing is saved`() =
        launch {
            director.newGame()
            frame()
            moveTo("Midpoint checkpoint")
            scene.update(0f)
            director.close(completed = false)
            assertEquals(SaveGame(project.levels[0], assertNotNull(scene.puzzle.checkpointId)), saved())
        }

    @Test fun `closing after completion neither goes back to a checkpoint nor revives a finished game`() =
        launch {
            director.newGame()
            frame()
            finishFirstLevel()
            frame()
            director.close(completed = true)
            assertEquals(SaveGame(project.levels[1]), saved())
            director.nextLevel()
            frame()
            standAt("Room 3 checkpoint")
            standAt("Room 4 checkpoint")
            standAt("Final exit")
            now += RETRY_WAIT
            frame()
            director.close(completed = true)
            assertEquals(SaveLoad.Missing, saves.load(project.id))
        }

    private companion object {
        const val RETRY_WAIT = 60_000_000_000L
    }
}
