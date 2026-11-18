package com.kotlin.game.engine.assets

import java.nio.file.Files
import java.nio.file.Path

/** Inspects local OBJ and MTL dependencies before any project files are copied. */
object ModelDependencies {
    /** Returns the OBJ, MTL, and diffuse texture files, reporting missing dependencies. */
    fun collect(source: Path): List<Path> {
        val obj = source.toAbsolutePath().normalize()
        require(Files.isRegularFile(obj)) { "Missing model '$obj'" }
        val files = linkedSetOf(obj)
        fun dependency(name: String, owner: Path): Path {
            val normalized = name.trim().replace('\\', '/')
            require(normalized.isNotBlank() && !normalized.startsWith('/') && !normalized.contains(':')) { "Invalid dependency '$name' in $owner" }
            val path = owner.parent.resolve(normalized).normalize()
            require(Files.isRegularFile(path)) { "Missing dependency '$name' referenced by $owner" }
            return path
        }
        Files.readAllLines(obj).forEach { line ->
            if (line.trimStart().startsWith("mtllib ")) {
                val mtl = dependency(line.trim().substringAfter(' '), obj)
                files.add(mtl)
                Files.readAllLines(mtl).forEach { materialLine ->
                    if (materialLine.trimStart().startsWith("map_Kd ")) {
                        val texture = materialLine.trim().substringAfter(' ').trim()
                        require(!texture.startsWith('-')) { "Unsupported diffuse texture options in $mtl: $texture" }
                        files.add(dependency(texture, mtl))
                    }
                }
            }
        }
        return files.toList()
    }
}
