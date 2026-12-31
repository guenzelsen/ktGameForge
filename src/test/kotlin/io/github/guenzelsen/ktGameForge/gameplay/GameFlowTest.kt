package io.github.guenzelsen.ktGameForge.gameplay

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameFlowTest {
    @Test
    fun `starts on the title screen without running`() {
        val flow = GameFlow()
        assertEquals(GameScreen.TITLE, flow.screen)
        assertFalse(flow.running)
        flow.update(escapePressed = true, completed = false)
        assertEquals(GameScreen.TITLE, flow.screen)
    }

    @Test
    fun `escape toggles pause while playing`() {
        val flow = GameFlow().also { it.play() }
        assertTrue(flow.running)
        flow.update(escapePressed = true, completed = false)
        assertEquals(GameScreen.PAUSED, flow.screen)
        assertFalse(flow.running)
        flow.update(escapePressed = true, completed = false)
        assertEquals(GameScreen.PLAYING, flow.screen)
    }

    @Test
    fun `completion shows the completion screen and play restarts`() {
        val flow = GameFlow().also { it.play() }
        flow.update(escapePressed = false, completed = true)
        assertEquals(GameScreen.COMPLETE, flow.screen)
        flow.update(escapePressed = true, completed = true)
        assertEquals(GameScreen.COMPLETE, flow.screen)
        flow.play()
        assertEquals(GameScreen.PLAYING, flow.screen)
    }

    @Test
    fun `completion before play is ignored`() {
        val flow = GameFlow()
        flow.update(escapePressed = false, completed = true)
        assertEquals(GameScreen.TITLE, flow.screen)
    }

    @Test
    fun `completion leads to the level screen while levels remain`() {
        val flow = GameFlow().also { it.play() }
        flow.update(escapePressed = false, completed = true, hasNextLevel = true)
        assertEquals(GameScreen.LEVEL_COMPLETE, flow.screen)
        assertFalse(flow.running)
    }

    @Test
    fun `cancelling a new game returns to the screen that asked`() {
        val flow = GameFlow()
        flow.confirmNewGame()
        assertEquals(GameScreen.CONFIRM_NEW_GAME, flow.screen)
        flow.cancelNewGame()
        assertEquals(GameScreen.TITLE, flow.screen)
        flow.play()
        flow.pause()
        flow.confirmNewGame()
        flow.update(escapePressed = true, completed = false)
        assertEquals(GameScreen.PAUSED, flow.screen)
    }

    @Test
    fun `settings return to the screen that opened them`() {
        val flow = GameFlow()
        flow.openSettings()
        assertEquals(GameScreen.SETTINGS, flow.screen)
        assertFalse(flow.running)
        flow.update(escapePressed = true, completed = false)
        assertEquals(GameScreen.TITLE, flow.screen)

        flow.play()
        flow.openSettings()
        assertEquals(GameScreen.PLAYING, flow.screen)
        flow.pause()
        flow.openSettings()
        flow.closeSettings()
        assertEquals(GameScreen.PAUSED, flow.screen)
    }

    @Test
    fun `pause only applies to a running game`() {
        val flow = GameFlow()
        flow.pause()
        assertEquals(GameScreen.TITLE, flow.screen)
        flow.resume()
        assertEquals(GameScreen.TITLE, flow.screen)
    }
}
