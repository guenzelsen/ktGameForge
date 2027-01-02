package io.github.guenzelsen.ktGameForge.gui

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createFile
import kotlin.io.path.createParentDirectories
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class EngineCheckoutTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `the checkout is found above a built or installed jar`() {
        val engine = directory.resolve("engine")
        engine.resolve("build-logic/settings.gradle.kts").createParentDirectories().createFile()

        assertEquals(engine, EngineCheckout.above(engine.resolve("build/install/app/lib/editor.jar")))
        assertNull(EngineCheckout.above(directory.resolve("app/lib/editor.jar")))
        assertNotNull(EngineCheckout.find())
    }
}
