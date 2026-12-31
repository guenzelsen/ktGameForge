package io.github.guenzelsen.ktGameForge.gradle

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property

/** Settings of the `ktGameForge` block in a build script. */
interface KtGameForgeExtension {
    /** The project folder that `editor`, `play` and `packageApp` use unless `-PgameProject` names another. */
    val gameDirectory: DirectoryProperty

    /** Name of the packaged app, its folder and its launcher. */
    val appName: Property<String>
}
