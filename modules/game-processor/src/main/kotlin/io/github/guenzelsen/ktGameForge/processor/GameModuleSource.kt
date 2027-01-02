package io.github.guenzelsen.ktGameForge.processor

import io.github.guenzelsen.ktGameForge.scene.SettingType

/** The Kotlin source of the generated module. */
internal class GameModuleSource(
    game: String,
    private val behaviors: List<BehaviorModel>,
    private val systems: List<SystemModel>,
    private val actions: List<ActionModel>,
) {
    /** Named after the game, so modules of two games never share a class. */
    val className: String = game.split(NOT_IDENTIFIER).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }.let(::identifier) + "GameModule"

    /** Annotated classes by the alias they are imported under, which cannot clash with the engine's or each other's names. */
    private val aliases =
        buildList {
            this@GameModuleSource.behaviors.mapTo(this) { it.className }
            this@GameModuleSource.systems.mapTo(this) { it.className }
            this@GameModuleSource.actions.mapTo(this) { it.enumName }
        }
            .distinct()
            .withIndex()
            .associate { (index, name) -> name to "${identifier(name.substringAfterLast('.').replace(NOT_IDENTIFIER, ""))}_$index" }

    private val withSettings = behaviors.filter { it.settings.isNotEmpty() }

    /** The whole file. */
    fun text(): String =
        buildString {
            appendLine("package $PACKAGE")
            appendLine()
            IMPORTS.forEach { appendLine("import $it") }
            // Imports also reach classes without a package, which a qualified name cannot.
            aliases.forEach { (name, alias) -> appendLine("import ${name.split('.').joinToString(".") { "`$it`" }} as $alias") }
            appendLine()
            appendLine("/** Generated from the annotations in the game's code. */")
            appendLine("internal class $className : GameModule {")
            appendSettings()
            appendMap("behaviors", "String, (ComponentFile) -> Behavior", behaviors.map(::factory))
            appendLine("    override val behaviorSettings: Map<String, List<BehaviorSetting>> by lazy {")
            appendLine("        mapOf(${withSettings.joinToString { "${literal(it.name)} to ${settingsOf(it)}" }})")
            appendLine("    }")
            appendLine()
            appendMap("inputActions", "Enum<*>, InputActionDeclaration", actions.map(::action))
            appendLine("    override fun systems(scene: Scene): List<EngineSystem> = listOf(")
            systems.forEach { appendLine("        ${alias(it.className)}(${if (it.takesScene) "scene" else ""}),") }
            appendLine("    )")
            appendLine("}")
        }

    /**
     * One list per behavior; the defaults come from an instance, because KSP does not see initial values. They are lazy, as
     * an error while `ServiceLoader` creates the module would hide the message.
     */
    private fun StringBuilder.appendSettings() =
        withSettings.forEach { behavior ->
            appendLine("    private val ${settingsOf(behavior)}: List<BehaviorSetting> by lazy {")
            appendLine("        BehaviorSetting.fromDefaults(${literal(behavior.name)}, ::${alias(behavior.className)}) {")
            appendLine("            listOf(")
            behavior.settings.forEach {
                appendLine("                BehaviorSetting.${accessor(it)}(${literal(it.name)}, it.`${it.property}`),")
            }
            appendLine("            )")
            appendLine("        }")
            appendLine("    }")
            appendLine()
        }

    private fun StringBuilder.appendMap(
        property: String,
        types: String,
        entries: List<String>,
    ) {
        appendLine("    override val $property: Map<$types> = mapOf(")
        entries.forEach { appendLine("        $it,") }
        appendLine("    )")
        appendLine()
    }

    private fun factory(behavior: BehaviorModel): String {
        val assignments =
            behavior.settings.withIndex().joinToString("") { (index, setting) ->
                "; it.`${setting.property}` = ${settingsOf(behavior)}[$index].${accessor(setting)}(config)"
            }
        val create = "${alias(behavior.className)}(config)"
        val body = if (assignments.isEmpty()) create else "$create.also { ${assignments.removePrefix("; ")} }"
        return "${literal(behavior.name)} to { config: ComponentFile -> $body }"
    }

    private fun action(action: ActionModel): String {
        val declaration = action.declaration
        val arguments =
            listOf(
                literal(declaration.id),
                literal(declaration.label),
                "InputDevice.${declaration.device}",
                declaration.code,
                "GamepadButton.${declaration.gamepad}",
            )
        return "${alias(action.enumName)}.`${action.entry}` to InputActionDeclaration(${arguments.joinToString()})"
    }

    private fun alias(className: String) = aliases.getValue(className)

    private fun settingsOf(behavior: BehaviorModel) = "settings${behaviors.indexOf(behavior)}"

    private fun accessor(setting: SettingModel) =
        when (setting.type) {
            SettingType.NUMBER -> "number"
            SettingType.BOOLEAN -> "boolean"
            SettingType.TEXT -> "text"
        }

    companion object {
        const val PACKAGE = "io.github.guenzelsen.ktGameForge.generated"

        private val NOT_IDENTIFIER = Regex("[^A-Za-z0-9]+")

        private val IMPORTS =
            listOf(
                "input.api.GamepadButton",
                "input.api.InputActionDeclaration",
                "input.api.InputDevice",
                "kernel.EngineSystem",
                "scene.Behavior",
                "scene.BehaviorSetting",
                "scene.ComponentFile",
                "scene.GameModule",
                "scene.Scene",
            ).map { "io.github.guenzelsen.ktGameForge.$it" }

        /** An identifier cannot start with a digit. */
        private fun identifier(name: String) = if (name.firstOrNull()?.isDigit() == true) "_$name" else name

        /** [text] as a Kotlin string literal. */
        private fun literal(text: String) =
            buildString {
                append('"')
                text.forEach { character ->
                    when {
                        character in "\\\"$" -> append('\\').append(character)
                        character.isISOControl() -> append("\\u%04x".format(character.code))
                        else -> append(character)
                    }
                }
                append('"')
            }
    }
}
