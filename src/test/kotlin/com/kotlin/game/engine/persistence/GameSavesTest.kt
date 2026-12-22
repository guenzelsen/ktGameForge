package com.kotlin.game.engine.persistence

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class GameSavesTest {
    @TempDir lateinit var temporary: Path

    private val id = UUID.randomUUID().toString()

    @Test fun `a save round trips and can be deleted`() {
        val saves = GameSaves(temporary.resolve("saves"))
        assertEquals(SaveLoad.Missing, saves.load(id))
        val save = SaveGame("scenes/two.scene.json", "checkpoint")
        saves.write(id, save)
        assertEquals(SaveLoad.Found(save), saves.load(id))
        saves.delete(id)
        assertEquals(SaveLoad.Missing, saves.load(id))
    }

    @Test fun `unusable files are reported and left in place`() {
        val saves = GameSaves(temporary)
        val file = temporary.resolve("$id.json")
        listOf("", "{ not json", "{}", """{"level":"scenes/a.json","version":99}""").forEach { content ->
            Files.writeString(file, content)
            assertIs<SaveLoad.Corrupt>(saves.load(id), content)
            assertEquals(content, Files.readString(file))
        }
    }

    @Test fun `only a project id can name a save file`() {
        assertFailsWith<IllegalArgumentException> { GameSaves(temporary).load("../escape") }
    }
}
