package io.github.guenzelsen.ktGameForge.processor

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the processor rejects. That its output compiles and works is tested in the root project. */
class GameProcessorTest {
    @TempDir
    lateinit var directory: Path

    private fun run(source: String) = ProcessorRun(Files.createTempDirectory(directory, "run"), source)

    /** Checks that each source, by the message it should cause, fails with just that one message. */
    private fun assertRejected(vararg sources: Pair<String, String>) =
        sources.forEach { (message, source) ->
            val run = run(source)
            assertEquals(1, run.errors.size, "$source: ${run.errors}")
            assertContains(run.errors.single(), message, message = source)
        }

    @Test
    fun `code without annotations generates nothing`() {
        val run = run("class Plain(config: ComponentFile) : Behavior(config)")

        assertTrue(run.errors.isEmpty())
        assertTrue(run.files.isEmpty())
    }

    @Test
    fun `the module is named after the game and listed as a service`() {
        val run = ProcessorRun(directory, """@GameBehavior("own") class Own(config: ComponentFile) : Behavior(config)""", game = "2nd my-game")

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        assertContains(run.module, "class _2ndMyGameGameModule : GameModule")
        assertEquals(
            "io.github.guenzelsen.ktGameForge.generated._2ndMyGameGameModule",
            run.files.getValue("io.github.guenzelsen.ktGameForge.scene.GameModule").trim(),
        )
    }

    @Test
    fun `behavior names must be new and not blank`() =
        assertRejected(
            "needs a name" to """@GameBehavior(" ") class A(config: ComponentFile) : Behavior(config)""",
            "'door' is built into the engine" to """@GameBehavior("door") class A(config: ComponentFile) : Behavior(config)""",
            "'own' is already used by 'A'" to
                """
                @GameBehavior("own") class A(config: ComponentFile) : Behavior(config)
                @GameBehavior("own") class B(config: ComponentFile) : Behavior(config)
                """,
        )

    @Test
    fun `behaviors must be classes the module can create`() =
        assertRejected(
            "must extend Behavior" to """@GameBehavior("own") class A(config: ComponentFile)""",
            "must be a class" to """@GameBehavior("own") object A : Behavior(ComponentFile())""",
            "must not be abstract" to """@GameBehavior("own") abstract class A(config: ComponentFile) : Behavior(config)""",
            "must not be an inner class" to """class Outer { @GameBehavior("own") inner class A(config: ComponentFile) : Behavior(config) }""",
            "must not have type parameters" to """@GameBehavior("own") class A<T>(config: ComponentFile) : Behavior(config)""",
            "must be public or internal" to """@GameBehavior("own") private class A(config: ComponentFile) : Behavior(config)""",
            "must be public or internal" to """private class Outer { @GameBehavior("own") class A(config: ComponentFile) : Behavior(config) }""",
            "only a ComponentFile" to """@GameBehavior("own") class A(config: ComponentFile, speed: Float) : Behavior(config)""",
            "only a ComponentFile" to """@GameBehavior("own") class A : Behavior(ComponentFile())""",
            "only a ComponentFile" to """@GameBehavior("own") class A private constructor(config: ComponentFile) : Behavior(config)""",
        )

    /** Checks that [source] fails at [place] without writing a module. KSP adds the compiler's own messages. */
    private fun assertUnresolved(
        place: String,
        source: String,
    ) {
        val run = run(source)
        assertContains(run.errors.firstOrNull().orEmpty(), "does not exist or has the wrong type", message = source)
        assertEquals(place, run.places.first(), source)
        assertTrue(run.files.keys.none { "GameModule" in it }, source)
    }

    @Test
    fun `code that does not resolve is an error`() {
        assertUnresolved("A", """@GameBehavior("own") class A(config: ComponentFile) : Missing(config)""")
        assertUnresolved("speed", behaviorWith("@Setting var speed: Missing = 1f"))
        assertUnresolved("Fast", overriding("open var speed = 1f", "override var speed = FAST_SPEED"))
    }

    @Test
    fun `annotation arguments that do not compile are an error`() =
        listOf(
            "@GameBehavior class A(config: ComponentFile) : Behavior(config)",
            "@GameBehavior(MISSING) class A(config: ComponentFile) : Behavior(config)",
            "@GameBehavior(5) class A(config: ComponentFile) : Behavior(config)",
            behaviorWith("@Setting(MISSING) var speed = 1f"),
            behaviorWith("@Setting(5) var speed = 1f"),
            "@GameSystem(MISSING) class A : EngineSystem { $INSTALL }",
            "@GameSystem(after = [Missing::class]) class A : EngineSystem { $INSTALL }",
            "@GameSystem(before = [Missing::class]) class A : EngineSystem { $INSTALL }",
            "@GameInput enum class Controls { @Binding(key = Key.F) A }",
            "@GameInput enum class Controls { @Binding(MISSING, key = Key.F) A }",
            """@GameInput enum class Controls { @Binding("A", key = Key.MISSING) A }""",
            """@GameInput enum class Controls { @Binding("A", key = MouseButton.LEFT) A }""",
            """@GameInput enum class Controls { @Binding("A", key = null) A }""",
        ).forEach { source ->
            val place = Regex("@Setting|enum").find(source)?.let { if (it.value == "enum") "Controls" else "speed" } ?: "A"
            assertUnresolved(place, source)
        }

    @Test
    fun `an incremental build after one that failed still lists unchanged files`() {
        fun build(
            base: String,
            changed: Set<String>,
        ) = ProcessorRun(
            directory,
            mapOf(
                "One.kt" to """@GameBehavior("one") class One(config: ComponentFile) : $base(config)""",
                "Two.kt" to """@GameBehavior("two") class Two(config: ComponentFile) : Behavior(config)""",
            ),
            changed = changed,
        )
        build("Behavior", setOf("One.kt", "Two.kt"))
        assertTrue(build("Behavoir", setOf("One.kt")).errors.isNotEmpty())

        val fixed = build("Behavior", setOf("One.kt"))
        assertTrue(fixed.errors.isEmpty(), fixed.errors.toString())
        listOf("\"one\"", "\"two\"").forEach { assertContains(fixed.module, it) }
    }

    @Test
    fun `constants and aliases work in annotations`() {
        val source =
            """
            const val PREFIX = "my"
            typealias Registered = io.github.guenzelsen.ktGameForge.scene.GameBehavior
            @Registered(PREFIX + "-one") class One(config: ComponentFile) : Behavior(config) { @Setting("${'$'}{PREFIX}Speed") var speed = 1f }
            @Named("two") class Two(config: ComponentFile) : Behavior(config) { @Setting var size = 1f }
            @GameSystem class System : EngineSystem { $INSTALL }
            typealias Renamed = System
            @GameSystem(before = [Renamed::class]) class Under : EngineSystem { $INSTALL }
            @GameInput enum class Controls { @Binding(PREFIX, mouse = LEFT, gamepad = GamepadButton.Y) A }
            """
        val imports =
            """
            import io.github.guenzelsen.ktGameForge.input.api.MouseButton.LEFT
            import io.github.guenzelsen.ktGameForge.scene.GameBehavior as Named

            """.trimIndent()
        val run = run(imports + source)

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        listOf("\"my-one\"", "\"mySpeed\"", "\"two\"", "\"size\"", "System_", "\"my\", InputDevice.MOUSE, 0, GamepadButton.Y").forEach {
            assertContains(run.module, it)
        }
    }

    @Test
    fun `a type that another processor generates is waited for`() {
        val run =
            ProcessorRun(
                directory,
                """
                @GameBehavior("enemy") class Enemy(config: ComponentFile) : BaseEnemy(config)
                @GameBehavior("plain") class Plain(config: ComponentFile) : Behavior(config) { @Setting var speed = 1f }
                """,
                otherProcessors = listOf(OneFileProcessor("abstract class BaseEnemy(config: ComponentFile) : Behavior(config) { @Setting var health = 1f }")),
            )

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        listOf("\"enemy\"", "\"plain\"", "\"speed\"", "\"health\"").forEach { assertContains(run.module, it) }
    }

    @Test
    fun `annotated code that another processor generates is reported instead of left out`() {
        val late = OneFileProcessor("""@GameBehavior("late") class Late(config: ComponentFile) : Behavior(config)""")
        val run = ProcessorRun(directory, behaviorWith(""), otherProcessors = listOf(late))

        assertContains(run.errors.single(), "too late")
    }

    @Test
    fun `code that another processor defers is registered once`() {
        val plain = ProcessorRun(Files.createTempDirectory(directory, "run"), behaviorWith("@Setting var speed = 1f"), otherProcessors = listOf(DeferringProcessor()))
        assertTrue(plain.errors.isEmpty(), plain.errors.toString())
        assertContains(plain.module, "\"own\"")

        // Both processors defer this one.
        val waiting =
            ProcessorRun(
                Files.createTempDirectory(directory, "run"),
                """@GameBehavior("enemy") class Enemy(config: ComponentFile) : BaseEnemy(config)""",
                otherProcessors = listOf(DeferringProcessor(), OneFileProcessor("abstract class BaseEnemy(config: ComponentFile) : Behavior(config)")),
            )
        assertTrue(waiting.errors.isEmpty(), waiting.errors.toString())
        assertContains(waiting.module, "\"enemy\"")
    }

    @Test
    fun `action IDs can be written in a properties file`() {
        val source = """@GameInput enum class Controls { @Binding("Boost", key = Key.F) BOOST, @Binding("Aim", key = Key.G) `AIM FAR` }"""
        val run = ProcessorRun(directory, source, game = "My = Game")

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        listOf("\"My-Game/Controls.BOOST\"", "\"My-Game/Controls.AIM-FAR\"").forEach { assertContains(run.module, it) }
    }

    @Test
    fun `annotated code that another processor generates is found when the game has none itself`() {
        val late = OneFileProcessor("""@GameBehavior("late") class Late(config: ComponentFile) : Behavior(config)""")
        val run = ProcessorRun(directory, "class Plain", otherProcessors = listOf(late))

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        assertContains(run.module, "\"late\"")
    }

    @Test
    fun `internal settings work in the game but not in a compiled base class`() {
        val own = run(behaviorWith("@Setting internal var hidden = 1f; @Setting var readable = 1f\n internal set"))
        assertTrue(own.errors.isEmpty(), own.errors.toString())
        listOf("\"hidden\"", "\"readable\"").forEach { assertContains(own.module, it) }

        val compiled =
            run(
                """
                import io.github.guenzelsen.ktGameForge.processor.LibraryInternals
                @GameBehavior("own") class A(config: ComponentFile) : LibraryInternals(config)
                """,
            )
        listOf("'hidden'", "'readable'").forEach { name ->
            val error = compiled.errors.single { name in it }
            assertContains(error, "must be public, because 'LibraryInternals' is in another module")
        }
        assertEquals(listOf<String?>("A", "A"), compiled.places)
    }

    @Test
    fun `an override and a compiled base class keep the setting`() {
        val source =
            """
            abstract class Mover(config: ComponentFile) : Behavior(config) { @Setting open var speed = 1f }
            @GameBehavior("fast") class Fast(config: ComponentFile) : Mover(config) { override var speed = 5f }
            @GameBehavior("library") class Library(config: ComponentFile) : LibraryBase(config)
            @GameBehavior("override") class Override(config: ComponentFile) : LibraryBase(config) { override var inherited = 2f }
            """
        val run = ProcessorRun(directory, "import io.github.guenzelsen.ktGameForge.processor.LibraryBase\n$source")

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        assertEquals(1, Regex("""number\("speed", it.`speed`\)""").findAll(run.module).count())
        assertEquals(2, Regex("""number\("stored", it.`inherited`\)""").findAll(run.module).count())
    }

    @Test
    fun `an override of an internal setting stays internal`() {
        val run = run(overriding("internal open var speed = 1f", "override var speed = 2f"))

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        assertContains(run.module, "\"speed\"")
    }

    @Test
    fun `an override whose type another processor generates is waited for`() {
        val source = overriding("open var speed = 1f", "override var speed = FAST_SPEED")
        val resolved = ProcessorRun(directory, source, otherProcessors = listOf(OneFileProcessor("const val FAST_SPEED = 2f")))
        assertTrue(resolved.errors.isEmpty(), resolved.errors.toString())
        assertContains(resolved.module, "\"speed\"")
    }

    @Test
    fun `an override inherits the visibility of the setter`() {
        fun override(body: String) =
            run(
                """
                import io.github.guenzelsen.ktGameForge.processor.LibrarySetter
                @GameBehavior("own") class A(config: ComponentFile) : LibrarySetter(config) { $body }
                """,
            ).errors

        assertContains(override("override var guarded = 2f").single(), "'guarded' and its setter must be public or internal")
        assertEquals(emptyList(), override("override var guarded = 2f\n public set"))
        assertEquals(emptyList(), override("public override var guarded = 2f"))
    }

    @Test
    fun `an annotation on any overridden property counts, and the widest visibility`() {
        val types =
            """
            interface HasSpeed { @Setting("pace") var speed: Float }
            abstract class Base(config: ComponentFile) : Behavior(config) { open var speed = 1f }
            abstract class Guarded(config: ComponentFile) : Behavior(config) { open var speed = 1f
                protected set }
            """
        listOf(
            """@GameBehavior("own") class A(config: ComponentFile) : Base(config), HasSpeed { override var speed = 2f }""",
            """@GameBehavior("own") class A(config: ComponentFile) : Base(config), HasSpeed""",
            """@GameBehavior("own") class A(config: ComponentFile) : Guarded(config), HasSpeed { override var speed = 2f }""",
            """
            abstract class Middle(config: ComponentFile) : Base(config), HasSpeed
            @GameBehavior("own") class A(config: ComponentFile) : Middle(config)
            """,
        ).forEach { source ->
            val run = run(types + source)
            assertTrue(run.errors.isEmpty(), "$source: ${run.errors}")
            assertEquals(1, Regex("""number\("pace", it.`speed`\)""").findAll(run.module).count(), source)
        }
    }

    @Test
    fun `a property that only shares its name with a setting is none`() {
        val extension = run(overriding("var speed = 1f", "private val String.speed get() = 2"))
        assertTrue(extension.errors.isEmpty(), extension.errors.toString())
        assertEquals(1, Regex("BehaviorSetting.number").findAll(extension.module).count())

        val own =
            run(
                """
                import io.github.guenzelsen.ktGameForge.processor.LibraryInternals
                @GameBehavior("own") class A(config: ComponentFile) : LibraryInternals(config) { var hidden = 1f }
                """,
            )
        assertContains(own.errors.single { "'hidden'" in it }, "because 'LibraryInternals' is in another module")
    }

    private fun overriding(
        setting: String,
        override: String,
    ) = """
        abstract class Mover(config: ComponentFile) : Behavior(config) { @Setting $setting }
        @GameBehavior("fast") class Fast(config: ComponentFile) : Mover(config) { $override }
        """

    @Test
    fun `settings must be properties the module can set`() =
        assertRejected(
            "must be a Float, Boolean or String" to behaviorWith("@Setting var speed = 1"),
            "must be a Float, Boolean or String" to behaviorWith("@Setting var label: String? = null"),
            "must be a var" to behaviorWith("@Setting val speed = 1f"),
            "needs an initial value" to behaviorWith("@Setting lateinit var label: String"),
            "must not be an extension" to behaviorWith("@Setting var String.speed: Float get() = 1f; set(value) = Unit"),
            "must be public or internal" to behaviorWith("@Setting private var speed = 1f"),
            "must be public or internal" to behaviorWith("@Setting var speed = 1f\n protected set"),
            // Once, although both behaviors inherit it.
            "must be a var" to
                """
                abstract class Base(config: ComponentFile) : Behavior(config) { @Setting val speed = 1f }
                @GameBehavior("a") class A(config: ComponentFile) : Base(config)
                @GameBehavior("b") class B(config: ComponentFile) : Base(config)
                """,
            "must be public or internal" to
                """
                abstract class Base(config: ComponentFile) : Behavior(config) { @Setting private var hidden = 1f }
                @GameBehavior("a") class A(config: ComponentFile) : Base(config)
                """,
            "two settings named 'speed'" to behaviorWith("""@Setting var speed = 1f; @Setting("speed") var other = 1f"""),
            "needs a class with @GameBehavior" to "class A(config: ComponentFile) : Behavior(config) { @Setting var speed = 1f }",
        )

    @Test
    fun `systems need a constructor the module can call`() =
        assertRejected(
            "must extend EngineSystem" to "@GameSystem class A",
            "only a Scene or no parameters" to "@GameSystem class A(speed: Float) : EngineSystem { $INSTALL }",
            // Only the system itself is wrong, not the rules that name it.
            "only a Scene or no parameters" to
                "@GameSystem class A(speed: Float) : EngineSystem { $INSTALL }\n${system("B", "after = [A::class]")}\n${system("C", "before = [A::class]")}",
        )

    @Test
    fun `systems run by name unless a rule says otherwise`() {
        assertOrder("ABC", system("C"), system("A"), system("B"))
        assertOrder("BCA", system("A", "after = [C::class]"), system("B"), system("C"))
        assertOrder("BCA", system("A"), system("B"), system("C", "before = [A::class]"))
        assertOrder("CBA", system("A", "after = [B::class]"), system("B", "after = [C::class]"), system("C"))
        assertOrder("BCA", system("A"), system("B", "before = [A::class, C::class]"), system("C", "after = [B::class], before = [A::class]"))
    }

    /** Checks that the module creates [systems] in the order of [names], however the source lists them. */
    private fun assertOrder(
        names: String,
        vararg systems: String,
    ) = listOf(systems.toList(), systems.reversed()).forEach { source ->
        val run = run(source.joinToString("\n"))
        assertTrue(run.errors.isEmpty(), run.errors.toString())
        val created = Regex("""(\w)_\d+\(\)""").findAll(run.module).joinToString("") { it.groupValues[1] }
        assertEquals(names, created, source.toString())
    }

    @Test
    fun `rules between systems must name the game's systems and not form a circle`() =
        assertRejected(
            "'Plain' in 'after' is not a @GameSystem" to "class Plain : EngineSystem { $INSTALL }\n${system("A", "after = [Plain::class]")}",
            "'AnimationSystem' in 'before' is not a @GameSystem" to system("A", "before = [AnimationSystem::class]"),
            "A -> A" to system("A", "after = [A::class]"),
            "A -> B -> A" to "${system("A", "after = [B::class]")}\n${system("B", "after = [A::class]")}",
            "A -> B -> A" to system("A", "after = [B::class], before = [B::class]") + "\n" + system("B"),
            // D only waits for the circle.
            "A -> B -> C -> A" to
                listOf(
                    system("A", "after = [B::class]"),
                    system("B", "after = [C::class]"),
                    system("C", "after = [A::class]"),
                    system("D", "after = [A::class]"),
                ).joinToString("\n"),
        )

    @Test
    fun `a system that another processor generates can be named in a rule`() {
        val late =
            OneFileProcessor(
                """
                import io.github.guenzelsen.ktGameForge.kernel.*
                @GameSystem class Late : EngineSystem { $INSTALL }
                """,
            )
        val run = ProcessorRun(directory, system("A", "after = [Late::class]"), otherProcessors = listOf(late))

        assertTrue(run.errors.isEmpty(), run.errors.toString())
        assertTrue(Regex("""Late_\d+\(\),\s+A_\d+\(\)""").containsMatchIn(run.module), run.module)
    }

    @Test
    fun `input actions need an enum with a usable binding on every entry`() =
        assertRejected(
            "must be an enum class" to "@GameInput class Controls",
            "must be public or internal" to """@GameInput private enum class Controls { @Binding("A", key = Key.F) A }""",
            "'A' needs a @Binding" to "@GameInput enum class Controls { A }",
            "needs a label" to """@GameInput enum class Controls { @Binding("", key = Key.F) A }""",
            "either a key or a mouse button" to """@GameInput enum class Controls { @Binding("A") A }""",
            "either a key or a mouse button" to """@GameInput enum class Controls { @Binding("A", key = Key.F, mouse = MouseButton.LEFT) A }""",
            "cannot use ESCAPE" to """@GameInput enum class Controls { @Binding("A", key = Key.ESCAPE) A }""",
            "Start button" to """@GameInput enum class Controls { @Binding("A", key = Key.F, gamepad = GamepadButton.START) A }""",
            "Another @GameInput enum is named 'Controls'" to
                """
                @GameInput enum class Controls { @Binding("A", key = Key.F) A }
                class Other { @GameInput enum class Controls { @Binding("A", key = Key.F) A } }
                """,
        )

    private fun behaviorWith(body: String) = """@GameBehavior("own") class A(config: ComponentFile) : Behavior(config) { $body }"""

    private fun system(
        name: String,
        rules: String = "",
    ) = "@GameSystem($rules) class $name : EngineSystem { $INSTALL }"

    private companion object {
        const val INSTALL = "override fun install(scheduler: SystemScheduler) = Unit"
    }
}
