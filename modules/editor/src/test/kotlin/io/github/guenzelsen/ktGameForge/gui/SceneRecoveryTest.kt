package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import io.github.guenzelsen.ktGameForge.scene.SceneSettings
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.*

class SceneRecoveryTest {
    @TempDir lateinit var directory: Path

    @Test fun `recovery writes a sidecar and keeps saved scene unchanged`() {
        val path = directory.resolve("room.scene.json")
        val saved = SceneFile()
        val recovered = saved.copy(settings = SceneSettings(shadows = false))
        SceneFiles.write(path, saved)
        SceneRecovery.write(path, recovered)
        assertEquals(saved, SceneFiles.read(path))
        assertEquals(recovered, SceneRecovery.read(path))
        assertNotEquals(saved, recovered)
        SceneRecovery.clear(path)
        assertFalse(SceneRecovery.available(path))
    }

    @Test fun `untitled recovery creates its user state directory`() {
        val virtualScene = directory.resolve("preferences/untitled.scene.json")
        val recovery = SceneFile(settings = SceneSettings(shadows = false))
        SceneRecovery.write(virtualScene, recovery)
        assertTrue(SceneRecovery.available(virtualScene))
        assertEquals(recovery, SceneRecovery.read(virtualScene))
    }
}
