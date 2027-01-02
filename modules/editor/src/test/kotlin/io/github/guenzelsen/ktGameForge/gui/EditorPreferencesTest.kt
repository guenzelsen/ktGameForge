package io.github.guenzelsen.ktGameForge.gui

import org.joml.Vector3f
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class EditorPreferencesTest {
    @TempDir
    lateinit var directory: Path

    private val first get() = directory.resolve("first")
    private val second get() = directory.resolve("second")
    private val third get() = directory.resolve("third")

    @Test
    fun `the project opened last comes first`() {
        val preferences = EditorPreferences(directory)
        preferences.addProjects(listOf(first, second))
        preferences.openedProject(second)
        preferences.addProjects(listOf(first, third))

        assertEquals(listOf(second, first, third).map(Path::toString), EditorPreferences(directory).data.projects)
    }

    @Test
    fun `a removed project stays away`() {
        val preferences = EditorPreferences(directory)
        preferences.addProjects(listOf(first, second))
        preferences.removeProject(first)

        assertEquals(listOf(second.toString()), EditorPreferences(directory).data.projects)
    }

    @Test
    fun `the list is unlimited but the quick list is short`() {
        val preferences = EditorPreferences(directory)
        preferences.addProjects((1..30).map { directory.resolve("game-$it") })

        assertEquals(30, preferences.data.projects.size)
        assertEquals(10, preferences.recentProjects.size)
    }

    @Test
    fun `two running editors keep each other's changes`() {
        val one = EditorPreferences(directory)
        val other = EditorPreferences(directory)
        one.openedProject(first)
        other.openedProject(second)
        one.save(Vector3f(1f, 2f, 3f), Vector3f())

        val saved = EditorPreferences(directory).data
        assertEquals(listOf(second, first).map(Path::toString), saved.projects)
        assertEquals(listOf(1f, 2f, 3f), saved.cameraPosition)
    }
}
