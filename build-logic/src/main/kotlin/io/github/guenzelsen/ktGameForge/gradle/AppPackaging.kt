package io.github.guenzelsen.ktGameForge.gradle

import org.gradle.api.Project
import org.gradle.api.plugins.JavaApplication
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.Sync
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaToolchainService

/** Native app image for this platform, with its own Java runtime and one exported game project. */
internal object AppPackaging {
    private const val APP_VERSION = "1.0"

    /** Read by the engine's `LaunchSettings`; jpackage replaces `$APPDIR` when the app starts. */
    private const val PACKAGED_PROJECT_OPTION = $$"-Dkge.packagedProject=$APPDIR/game"

    fun register(
        target: Project,
        extension: KtGameForgeExtension,
        gameProject: Provider<String>,
    ) {
        val application = target.extensions.getByType(JavaApplication::class.java)
        val packageDirectory = target.layout.buildDirectory.dir("package")

        val export =
            target.tasks.register("exportPackagedGame", JavaExec::class.java) {
                description = "Exports the game project that packageApp bundles."
                val sourceSets = target.extensions.getByType(SourceSetContainer::class.java)
                classpath = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME).runtimeClasspath
                mainClass.set(application.mainClass)
                jvmArgs(application.applicationDefaultJvmArgs.toList())
                val destination = packageDirectory.map { it.dir("game") }
                argumentProviders.add {
                    listOf("--project=${gameProject.get()}", "--export-project=${destination.get().asFile.path}")
                }
                // The export refuses an existing folder.
                doFirst {
                    destination.get().asFile.deleteRecursively()
                    destination
                        .get()
                        .asFile.parentFile
                        .mkdirs()
                }
            }

        val stage =
            target.tasks.register("stagePackage", Sync::class.java) {
                description = "Collects the libraries and the exported game for packageApp."
                val installDist = target.tasks.named("installDist", Sync::class.java)
                from(installDist.map { it.destinationDir.resolve("lib") })
                from(export.map { packageDirectory.get().dir("game") }) { into("game") }
                into(packageDirectory.map { it.dir("input") })
            }

        target.tasks.register("packageApp", Exec::class.java) {
            group = "distribution"
            description = "Builds a self-contained app image in build/jpackage with jpackage."
            dependsOn(stage)
            val output = target.layout.buildDirectory.dir("jpackage")
            val windows = System.getProperty("os.name").startsWith("Windows")
            val java = target.extensions.getByType(JavaPluginExtension::class.java)
            val jpackage =
                target.extensions
                    .getByType(JavaToolchainService::class.java)
                    .launcherFor(java.toolchain)
                    .map {
                        it.metadata.installationPath
                            .file(if (windows) "bin/jpackage.exe" else "bin/jpackage")
                            .asFile.path
                    }
            val input = packageDirectory.map { it.dir("input") }
            val mainJar = target.tasks.named("jar", Jar::class.java).flatMap { it.archiveFileName }
            // Replaced with the toolchain's jpackage just before running.
            executable = "jpackage"
            argumentProviders.add {
                val javaOptions = application.applicationDefaultJvmArgs + PACKAGED_PROJECT_OPTION
                listOf(
                    "--type",
                    "app-image",
                    "--name",
                    extension.appName.get(),
                    "--app-version",
                    APP_VERSION,
                    "--input",
                    input.get().asFile.path,
                    "--main-jar",
                    mainJar.get(),
                    "--main-class",
                    application.mainClass.get(),
                    "--dest",
                    output.get().asFile.path,
                ) + javaOptions.flatMap { listOf("--java-options", it) }
            }
            doFirst {
                // jpackage does not overwrite an image.
                output.get().asFile.deleteRecursively()
                executable = jpackage.get()
            }
        }
    }
}
