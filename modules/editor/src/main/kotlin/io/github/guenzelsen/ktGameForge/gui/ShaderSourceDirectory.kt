package io.github.guenzelsen.ktGameForge.gui

import java.net.JarURLConnection
import java.net.URL
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.toPath

/** Finds the engine's shader sources for the editor's reload field, also when a game in another repository starts it. */
object ShaderSourceDirectory {
    private const val SOURCE_DIRECTORY = "src/main/resources/shaders"
    private const val PROBE_SHADER = "vulkan/scene.vert"
    private const val PROBE_RESOURCE = "/shaders/$PROBE_SHADER"
    private const val JAR_PROTOCOL = "jar"
    private const val FILE_PROTOCOL = "file"

    /**
     * The shader sources of the engine checkout the running engine was built in. Outside a checkout, such as in a
     * packaged game, this is a relative path that the user replaces in the field.
     */
    fun default(): String =
        ShaderSourceDirectory::class.java
            .getResource(PROBE_RESOURCE)
            ?.let(::locate)
            ?.toString() ?: SOURCE_DIRECTORY

    /** Searches the parents of the jar or directory that [shader] was loaded from for the shader sources. */
    fun locate(shader: URL): Path? {
        val loadedFrom =
            when (shader.protocol) {
                JAR_PROTOCOL -> (shader.openConnection() as JarURLConnection).jarFileURL
                FILE_PROTOCOL -> shader
                else -> return null
            }.toURI().toPath()
        return generateSequence(loadedFrom.parent) { it.parent }
            .map { it.resolve(SOURCE_DIRECTORY) }
            .firstOrNull { it.resolve(PROBE_SHADER).isRegularFile() }
    }
}
