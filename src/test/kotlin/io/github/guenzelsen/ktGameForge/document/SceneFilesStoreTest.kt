package io.github.guenzelsen.ktGameForge.document

import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import io.github.guenzelsen.ktGameForge.testing.InMemoryTextStore
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

class SceneFilesStoreTest {
    private val path = Path.of("memory.scene.json")

    @Test
    fun `scenes round trip through a store without touching the disk`() {
        val store = InMemoryTextStore()
        val scene =
            SceneFile(
                objects =
                    listOf(
                        ObjectFile(
                            Uuid
                                .random()
                                .toString(),
                            "Crate",
                        ),
                    ),
            )
        SceneFiles.write(path, scene, store)
        assertEquals(setOf(path), store.documents.keys)
        assertEquals(scene, SceneFiles.read(path, store))
    }

    @Test
    fun `a missing document is reported as an invalid scene`() {
        assertFailsWith<IllegalArgumentException> { SceneFiles.read(path, InMemoryTextStore()) }
    }
}
