package io.github.guenzelsen.ktGameForge.processor

import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import io.github.guenzelsen.ktGameForge.input.api.Binding
import io.github.guenzelsen.ktGameForge.input.api.GameInput
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.InputActionDeclaration
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton

/** Reads and checks the enums marked with [GameInput]. Action IDs start with the name of the [game]. */
internal class InputReader(
    private val resolver: Resolver,
    logger: KSPLogger,
    private val game: String,
) {
    private val rules = ClassRules(resolver, logger)

    /** The valid actions in declaration order; every problem found is logged. */
    fun read(): List<ActionModel> {
        val enumsByName = mutableMapOf<String, KSClassDeclaration>()
        return resolver
            .getSymbolsWithAnnotation(GameInput::class.java.name)
            .filterIsInstance<KSClassDeclaration>()
            .distinct()
            .sortedBy { it.qualifiedName?.asString() }
            .filter { type ->
                val name = type.simpleName.asString()
                when {
                    type.classKind != ClassKind.ENUM_CLASS -> rules.report("'$name' must be an enum class", type)
                    !rules.isReachable(type) -> rules.report("'$name' must be public or internal", type)
                    // The simple name is part of the action IDs.
                    enumsByName.putIfAbsent(name, type) != null -> rules.report("Another @GameInput enum is named '$name' too", type)
                    else -> true
                }
            }.flatMap(::actions)
            .toList()
    }

    private fun actions(type: KSClassDeclaration): Sequence<ActionModel> =
        entries(type)
            .mapNotNull { entry ->
                val name = entry.simpleName.asString()
                val binding = AnnotationValues.of(entry, Binding::class)?.let(::binding)
                val problem = if (binding == null) "'$name' needs a @Binding" else problem(name, binding)
                if (binding == null || problem != null) {
                    rules.report(checkNotNull(problem), entry)
                    return@mapNotNull null
                }
                val declaration = declaration("${idPart(game)}/${idPart(type.simpleName.asString())}.${idPart(name)}", binding)
                ActionModel(checkNotNull(type.qualifiedName).asString(), name, declaration, type.containingFile)
            }

    private fun binding(values: AnnotationValues) =
        Binding(
            values.text(Binding::label.name),
            values.entry<Key>(Binding::key.name),
            values.entry<MouseButton>(Binding::mouse.name),
            values.entry<GamepadButton>(Binding::gamepad.name),
        )

    private fun problem(
        name: String,
        binding: Binding,
    ): String? =
        when {
            binding.label.isBlank() -> "'$name' needs a label for the settings menu"
            (binding.key == Key.NONE) == (binding.mouse == MouseButton.NONE) -> "'$name' needs either a key or a mouse button"
            binding.key in Key.RESERVED -> "'$name' cannot use ${binding.key}, which the engine uses itself"
            binding.gamepad == GamepadButton.START -> "'$name' cannot use the gamepad's Start button, which pauses the game"
            else -> null
        }

    private fun declaration(
        id: String,
        binding: Binding,
    ) = if (binding.key != Key.NONE) {
        InputActionDeclaration.key(id, binding.label, binding.key, binding.gamepad)
    } else {
        InputActionDeclaration.mouse(id, binding.label, binding.mouse, binding.gamepad)
    }

    companion object {
        /** What a key in a properties file, such as the one for `--input`, cannot hold without escapes. */
        private val NOT_IN_ID = Regex("""[\s=:#!\\]+""")

        private fun idPart(name: String) = name.replace(NOT_IN_ID, "-")

        /** The entries of the enum [type]. */
        fun entries(type: KSClassDeclaration): Sequence<KSClassDeclaration> =
            type.declarations
                .filterIsInstance<KSClassDeclaration>()
                .filter { it.classKind == ClassKind.ENUM_ENTRY }
    }
}
