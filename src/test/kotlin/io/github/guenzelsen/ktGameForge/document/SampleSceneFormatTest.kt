package io.github.guenzelsen.ktGameForge.document

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every shipped scene and prefab is in the current format: loading and saving it must keep the data and reach a fixed point. */
class SampleSceneFormatTest {
    @Test
    fun `every shipped scene and prefab survives encode and decode and then stays stable`() {
        val documents =
            listOf("samples/linked-rooms", "modules/runtime/src/main/resources").flatMap { root ->
                Files.walk(Path.of(root)).use { paths ->
                    paths.filter { it.toString().endsWith(".scene.json") || it.toString().endsWith(".prefab.json") }.toList()
                }
            }
        assertTrue(documents.size > MINIMUM_DOCUMENTS)
        documents.forEach { document ->
            val scene = SceneFiles.read(document)
            val encoded = SceneFiles.encode(scene)
            val decoded = SceneFiles.decode(encoded)
            assertEquals(scene, decoded, "$document")
            assertEquals(encoded, SceneFiles.encode(decoded), "$document")
        }
    }

    private companion object {
        const val MINIMUM_DOCUMENTS = 8
    }
}
