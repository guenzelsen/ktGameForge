package io.github.guenzelsen.ktGameForge.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ApplicationPlugin
import org.gradle.api.plugins.JavaApplication
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer

/**
 * Turns a build into an application on the engine: sets the JVM flags and adds the `editor`, `play` and
 * `packageApp` tasks. The build script still chooses the main class and the dependencies.
 */
class KtGameForgePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply(ApplicationPlugin::class.java)
        val extension = target.extensions.create(EXTENSION_NAME, KtGameForgeExtension::class.java)
        extension.gameDirectory.convention(target.layout.projectDirectory.dir(DEFAULT_GAME_DIRECTORY))
        extension.appName.convention(target.name)

        val application = target.extensions.getByType(JavaApplication::class.java)
        application.applicationDefaultJvmArgs = jvmFlags()

        // Opt in to a locally installed validation-layer manifest for Vulkan desktop checks.
        val validationLayers = target.providers.gradleProperty(VALIDATION_LAYER_PROPERTY)
        target.tasks.withType(JavaExec::class.java).configureEach {
            validationLayers.orNull?.let { environment(VALIDATION_LAYER_VARIABLE, it) }
        }

        val gameProject =
            target.providers
                .gradleProperty(GAME_PROJECT_PROPERTY)
                .map {
                    target.layout.projectDirectory
                        .dir(it)
                        .asFile.path
                }.orElse(extension.gameDirectory.map { it.asFile.path })
        registerLaunch(target, "editor", "Opens the game project in the editor.", "--editor", gameProject)
        registerLaunch(target, "play", "Starts the game.", "--game", gameProject)
        AppPackaging.register(target, extension, gameProject)
    }

    /** `--args` on the command line adds to the mode and project given here. */
    private fun registerLaunch(
        target: Project,
        taskName: String,
        taskDescription: String,
        mode: String,
        gameProject: Provider<String>,
    ) {
        target.tasks.register(taskName, JavaExec::class.java) {
            group = TASK_GROUP
            description = taskDescription
            val sourceSets = target.extensions.getByType(SourceSetContainer::class.java)
            classpath = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME).runtimeClasspath
            val application = target.extensions.getByType(JavaApplication::class.java)
            mainClass.set(application.mainClass)
            jvmArgs(application.applicationDefaultJvmArgs.toList())
            argumentProviders.add { listOf(mode, "--project=${gameProject.get()}") }
        }
    }

    /** LWJGL and imgui load native libraries, which a later JDK blocks without the first flag. */
    private fun jvmFlags(): List<String> =
        listOfNotNull(
            "--enable-native-access=ALL-UNNAMED",
            "-XstartOnFirstThread".takeIf { System.getProperty("os.name").startsWith("Mac") },
        )

    private companion object {
        const val EXTENSION_NAME = "ktGameForge"
        const val TASK_GROUP = "game"
        const val DEFAULT_GAME_DIRECTORY = "game"
        const val GAME_PROJECT_PROPERTY = "gameProject"
        const val VALIDATION_LAYER_PROPERTY = "vulkanValidationLayerPath"
        const val VALIDATION_LAYER_VARIABLE = "VK_LAYER_PATH"
    }
}
