package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import io.github.guenzelsen.ktGameForge.testing.UnusedGraphicsResources
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecoveryOffersTest {
    @TempDir
    lateinit var directory: Path

    private val untitled get() = directory.resolve("untitled.scene.json")
    private val level get() = directory.resolve("level.scene.json")
    private val work = sceneWith("Untitled work")

    private fun sceneWith(name: String) = SceneFile(objects = listOf(ObjectFile(id = UUID.randomUUID().toString(), name = name)))

    @Test
    fun `untitled work is offered after that of the opened scene`() {
        SceneRecovery.write(untitled, work)
        SceneRecovery.write(level, work)
        val offers = RecoveryOffers(untitled, level)

        assertEquals(level, offers.current)
        offers.close(level)
        assertEquals(untitled, offers.current)
        assertTrue(offers.isUntitled(untitled))
        offers.close(untitled)
        assertNull(offers.current)
    }

    @Test
    fun `a new untitled scene does not touch older work until the user has decided`() {
        SceneRecovery.write(untitled, work)
        val offers = RecoveryOffers(untitled, level)
        offers.sceneOpened(null)

        assertEquals(untitled, offers.current)
        assertNull(offers.autosavePath(null))
        assertEquals(level, offers.autosavePath(level))
        offers.close(untitled)
        assertEquals(untitled, offers.autosavePath(null))
    }

    @Test
    fun `an answered offer does not return with the next scene`() {
        SceneRecovery.write(untitled, work)
        val offers = RecoveryOffers(untitled, null)
        offers.close(untitled)
        offers.sceneOpened(level)

        assertNull(offers.current)
    }

    @Test
    fun `recovered untitled work does not belong to the open scene`() {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val scene = Scene()
            val session = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            SceneFiles.write(level, sceneWith("Level"))
            val documents = EditorDocuments(scene, assets, session, null) {}
            documents.openScene(level)

            session.create(GameObject(null, name = "Edit"))
            assertFailsWith<IllegalArgumentException> { documents.recoverUntitled(work) }
            assertEquals(listOf("Level", "Edit"), scene.gameObjects.map { it.name })
            documents.save()

            documents.recoverUntitled(work)
            assertEquals(listOf("Untitled work"), scene.gameObjects.map { it.name })
            assertNull(documents.currentPath)
            assertTrue(session.dirty)
        }
    }
}
