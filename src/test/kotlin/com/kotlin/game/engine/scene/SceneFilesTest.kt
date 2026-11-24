package com.kotlin.game.engine.scene

import com.kotlin.game.engine.assets.AssetManager
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.testing.UnusedGraphicsResources
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.util.UUID

class SceneFilesTest {
    private val parentId = UUID.randomUUID().toString()
    private val childId = UUID.randomUUID().toString()

    @Test
    fun `round trip keeps hierarchy transforms and references`() {
        val original =
            SceneFile(
                objects =
                    listOf(
                        ObjectFile(
                            id = parentId,
                            name = "Crate",
                            position = listOf(1f, 2f, 3f),
                            rotation = listOf(0f, 45f, 0f),
                            scale = listOf(2f, 1f, 1f),
                            useGravity = true,
                            children =
                                listOf(
                                    ObjectFile(
                                        id = childId,
                                        name = "Visible part",
                                        geometry = GeometryFile("model", "models/cactus_tall.obj", 0),
                                        texture = "textures/texture.png",
                                    ),
                                ),
                        ),
                    ),
                skybox =
                    listOf(
                        "textures/right.png",
                        "textures/left.png",
                        "textures/top.png",
                        "textures/bottom.png",
                        "textures/back.png",
                        "textures/front.png",
                    ),
            )
        val path = Files.createTempFile("scene-round-trip-", ".json")
        try {
            SceneFiles.write(path, original)
            assertEquals(original, SceneFiles.read(path))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    @Test
    fun `unsupported version has useful error`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                SceneFiles.decode("""{"version": 99, "objects": []}""")
            }
        assertTrue(error.message!!.contains("Unsupported scene version 99"))
    }

    @Test
    fun `missing asset has useful error`() {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val error =
                assertThrows(IllegalArgumentException::class.java) {
                    assets.model("models/does-not-exist.obj", 0)
                }
            assertTrue(error.message!!.contains("Missing asset 'models/does-not-exist.obj'"))
        }
    }

    @Test
    fun `duplicate IDs and unsafe asset paths are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            SceneFiles.validate(SceneFile(objects = listOf(ObjectFile(parentId, "A"), ObjectFile(parentId, "B"))))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SceneFiles.validate(SceneFile(objects = listOf(ObjectFile(parentId, "A", texture = "../secret.png"))))
        }
    }

    @Test
    fun `fog settings round trip and default to disabled`() {
        val fogged =
            SceneFile(settings = SceneSettings(fogEnabled = true, fogColor = listOf(0.1f, 0.2f, 0.3f), fogStart = 4f, fogEnd = 40f))
        val decoded = SceneFiles.decode(SceneFiles.encode(fogged)).settings!!
        assertEquals(true, decoded.fogEnabled)
        assertEquals(listOf(0.1f, 0.2f, 0.3f), decoded.fogColor)
        assertEquals(4f, decoded.fogStart)
        assertEquals(40f, decoded.fogEnd)
        val legacy = SceneFiles.decode("""{"version":4,"objects":[],"settings":{"spawn":[0,1,0]}}""").settings!!
        assertEquals(false, legacy.fogEnabled)
    }

    @Test
    fun `invalid fog settings are rejected`() {
        assertThrows(
            IllegalArgumentException::class.java,
        ) { SceneFiles.encode(SceneFile(settings = SceneSettings(fogStart = 10f, fogEnd = 10f))) }
        assertThrows(
            IllegalArgumentException::class.java,
        ) { SceneFiles.encode(SceneFile(settings = SceneSettings(fogColor = listOf(2f, 0f, 0f)))) }
        assertThrows(
            IllegalArgumentException::class.java,
        ) { SceneFiles.encode(SceneFile(settings = SceneSettings(fogColor = listOf(0f, 0f)))) }
    }
}
