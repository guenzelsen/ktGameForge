package io.github.guenzelsen.ktGameForge.assets

import com.google.gson.JsonParser
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import java.nio.file.Path

/** The example content of a new project: a floor, a light and a cube, which spins in a game with its own code. */
internal object ExampleTemplate {
    private const val LEVEL = "example.scene.json.template"
    private const val SOURCES = "src/main/kotlin"
    private const val OBJECTS = "objects"
    private const val COMPONENTS = "components"
    private const val TYPE = "type"
    private const val BEHAVIOR = "behavior"

    /** The behavior that the level names, and the input action that the behavior reads. */
    private val CODE = mapOf("Spinner.kt.template" to "Spinner.kt", "Controls.kt.template" to "Controls.kt")

    /** Replaces the empty level of [project]. Its behavior needs the code from [writeCode], so it is left out without [withCode]. */
    fun writeLevel(
        project: Project,
        withCode: Boolean,
    ) {
        if (withCode) {
            // Not checked as a scene here, because only the game itself knows the behavior.
            TemplateFiles.write(LEVEL, project.startupScene)
        } else {
            SceneFiles.write(project.startupScene, SceneFiles.decode(levelWithoutBehaviors()))
        }
    }

    /** Adds the example behavior and input action to the game repository in [root]. */
    fun writeCode(root: Path) = CODE.forEach { (resource, file) -> TemplateFiles.write(resource, root.resolve(SOURCES).resolve(file)) }

    private fun levelWithoutBehaviors(): String {
        val level = JsonParser.parseString(TemplateFiles.read(LEVEL)).asJsonObject
        level.getAsJsonArray(OBJECTS).forEach { item ->
            val components = item.asJsonObject.getAsJsonArray(COMPONENTS).iterator()
            while (components.hasNext()) {
                if (components.next().asJsonObject[TYPE].asString == BEHAVIOR) components.remove()
            }
        }
        // The name would promise what the cube cannot do without the behavior.
        return level.toString().replace("Spinning cube", "Cube")
    }
}
