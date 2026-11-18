package com.kotlin.game.engine.document

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The shipped scene is written in the legacy flat component format, which the codec migrates on load. Loading and saving it
 * must keep the data and reach a fixed point, so the refactor cannot silently change what the editor writes.
 */
class SampleSceneFormatTest {
    @Test
    fun `the linked rooms scene survives encode and decode and then stays stable`() {
        val scene = SceneFiles.read(Path.of(SAMPLE_SCENE))
        val encoded = SceneFiles.encode(scene)
        val decoded = SceneFiles.decode(encoded)
        assertEquals(scene, decoded)
        assertEquals(encoded, SceneFiles.encode(decoded))
    }

    private companion object {
        const val SAMPLE_SCENE = "samples/linked-rooms/scenes/main.scene.json"
    }
}
