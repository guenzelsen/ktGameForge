plugins {
    kotlin("jvm") version "2.3.0"
    application
    id("org.jlleitschuh.gradle.ktlint") version "13.1.0"
}

group = "org.example"
version = "1.0-SNAPSHOT"

kotlin {
    jvmToolchain(25)
}

repositories {
    mavenCentral()
}

val lwjglVersion = "3.4.0"
val jomlVersion = "1.10.8"
val imguiVersion = "1.90.0"
val lwjglNatives =
    when {
        System.getProperty("os.name").startsWith("Linux") ->
            if (System.getProperty("os.arch") == "aarch64") "natives-linux-arm64" else "natives-linux"
        System.getProperty("os.name").startsWith("Mac") ->
            if (System.getProperty("os.arch") == "aarch64") "natives-macos-arm64" else "natives-macos"
        System.getProperty("os.name").startsWith("Windows") -> "natives-windows"
        else -> error("Unsupported operating system: ${System.getProperty("os.name")}")
    }

extra["lwjglVersion"] = lwjglVersion
extra["jomlVersion"] = jomlVersion
extra["imguiVersion"] = imguiVersion
extra["lwjglNatives"] = lwjglNatives

// Shared by every engine module: Kotlin/JVM, JUnit 5 tests, and the version constants below.
subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "java-library")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    repositories { mavenCentral() }
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> { jvmToolchain(25) }
    dependencies {
        add("testImplementation", kotlin("test"))
        add("testImplementation", "org.junit.jupiter:junit-jupiter:5.13.4")
        add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
    }
    tasks.withType<Test> { useJUnitPlatform() }
}

dependencies {
    // The engine modules; only this application project sees the adapters and wires them together.
    listOf(
        "kernel",
        "math",
        "graphics-api",
        "platform-api",
        "platform-glfw",
        "gameplay-api",
        "scene",
        "content",
        "physics-api",
        "physics",
        "input",
        "audio",
        "render-opengl",
        "render-vulkan",
        "controls",
        "gameplay",
        "editor",
    ).forEach { implementation(project(":$it")) }
    testImplementation(project(":test-support"))

    // The Core LWJGL Platform
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))

    // The Modules
    implementation("org.lwjgl", "lwjgl")
    implementation("org.lwjgl", "lwjgl-glfw") // Window management
    implementation("org.lwjgl", "lwjgl-opengl") // The Graphics API
    implementation("org.lwjgl", "lwjgl-vulkan") // Experimental Vulkan backend
    implementation("org.lwjgl", "lwjgl-openal") // Audio output
    implementation("org.lwjgl", "lwjgl-stb")
    implementation("org.lwjgl", "lwjgl-assimp")
    implementation("org.lwjgl", "lwjgl-shaderc") // Runtime GLSL compilation for Vulkan shader reload

    // Native Binaries
    runtimeOnly("org.lwjgl", "lwjgl", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-glfw", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-opengl", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-openal", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-stb", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-assimp", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-shaderc", classifier = lwjglNatives)

    // Math Library
    implementation("org.joml:joml:$jomlVersion")
    implementation("com.google.code.gson:gson:2.11.0")

    // Gui Framework
    implementation("io.github.spair:imgui-java-binding:$imguiVersion")
    implementation("io.github.spair:imgui-java-lwjgl3:$imguiVersion")
    implementation("io.github.spair:imgui-java-app:$imguiVersion")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("com.kotlin.game.engine.core.MainKt")
    if (System.getProperty("os.name").startsWith("Mac")) {
        applicationDefaultJvmArgs = listOf("-XstartOnFirstThread")
    }
}

// Opt in to a locally installed validation-layer manifest for Vulkan desktop checks.
tasks.named<JavaExec>("run") {
    providers.gradleProperty("vulkanValidationLayerPath").orNull?.let { environment("VK_LAYER_PATH", it) }
}

// Convenience launchers for the sample game and the diagnostics; each forwards fixed arguments to the application.
val sampleProject =
    layout.projectDirectory
        .dir("samples/linked-rooms")
        .asFile.path

fun registerLaunch(
    taskName: String,
    taskDescription: String,
    vararg launchArgs: String,
) = tasks.register<JavaExec>(taskName) {
    group = "engine"
    description = taskDescription
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set(application.mainClass)
    jvmArgs(application.applicationDefaultJvmArgs.toList())
    args(*launchArgs)
    providers.gradleProperty("vulkanValidationLayerPath").orNull?.let { environment("VK_LAYER_PATH", it) }
}

registerLaunch("playSample", "Starts the sample puzzle game (samples/linked-rooms).", "--game", "--project=$sampleProject")
registerLaunch("editSample", "Opens the sample project in the editor.", "--editor", "--project=$sampleProject")
registerLaunch("smokeTest", "Renders 60 frames of the engine and exits.", "--smoke-test")
registerLaunch("editorSmokeTest", "Runs the editor integration smoke check.", "--editor-smoke-test")
registerLaunch(
    "gameplaySmokeTest",
    "Plays through the sample puzzle game automatically: puzzle, restart, shader recovery and cleanup.",
    "--smoke-test",
    "--gameplay-smoke-test",
    "--game",
)
registerLaunch("physicsBenchmark", "Runs the windowless 1,000-collider physics benchmark.", "--physics-benchmark")
registerLaunch("editorBenchmark", "Runs the windowless 520-object editor benchmark.", "--editor-benchmark")
registerLaunch("vulkanProbe", "Runs the Vulkan device and renderer probe.", "--vulkan-probe")

// A classpath catalog also works from installed distributions and JARs.
val assetCatalog =
    tasks.register("assetCatalog") {
        val resources = layout.projectDirectory.dir("src/main/resources")
        val output = layout.buildDirectory.file("generated/assets/assets.txt")
        inputs.dir(resources)
        outputs.file(output)
        doLast {
            output.get().asFile.apply {
                parentFile.mkdirs()
                writeText(
                    resources.asFile
                        .walkTopDown()
                        .filter { it.isFile }
                        .map {
                            it.relativeTo(resources.asFile).invariantSeparatorsPath
                        }.sorted()
                        .joinToString("\n"),
                )
            }
        }
    }
tasks.processResources { from(assetCatalog) }

// Include launch instructions and verification notes with each platform's native libraries.
distributions {
    main {
        contents {
            from("README.md")
            from("docs") { into("docs") }
            from("samples") { into("samples") }
        }
    }
}

// Developer tool: regenerates the generated rooms and props of samples/linked-rooms (see SampleGenerator).
tasks.register<JavaExec>("generateSample") {
    group = "application"
    description = "Extends samples/linked-rooms with the glTF-prop rooms."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.kotlin.game.engine.sample.SampleGenerator")
    args(
        layout.projectDirectory
            .dir("samples/linked-rooms")
            .asFile.path,
    )
    dependsOn("testClasses")
}

// Native app image for this platform, with its own Java runtime and one game project (-PgameProject=<folder>).
val packageName = "kotlin-game"
val packageDirectory = layout.buildDirectory.dir("package")
val gameProject =
    providers
        .gradleProperty("gameProject")
        .map {
            layout.projectDirectory
                .dir(it)
                .asFile.path
        }.orElse(sampleProject)

val exportPackagedGame =
    tasks.register<JavaExec>("exportPackagedGame") {
        description = "Exports the game project that packageApp bundles."
        classpath = sourceSets["main"].runtimeClasspath
        mainClass.set(application.mainClass)
        val destination = packageDirectory.map { it.dir("game") }
        val source = gameProject
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf("--project=${source.get()}", "--export-project=${destination.get().asFile.path}")
            },
        )
        // The export refuses an existing folder.
        doFirst {
            destination.get().asFile.deleteRecursively()
            packageDirectory.get().asFile.mkdirs()
        }
    }

val stagePackage =
    tasks.register<Sync>("stagePackage") {
        description = "Collects the libraries and the exported game for packageApp."
        from(tasks.installDist.map { it.destinationDir.resolve("lib") })
        from(exportPackagedGame.map { packageDirectory.get().dir("game") }) { into("game") }
        into(packageDirectory.map { it.dir("input") })
    }

tasks.register<Exec>("packageApp") {
    group = "distribution"
    description = "Builds a self-contained app image in build/jpackage with jpackage."
    dependsOn(stagePackage)
    val output = layout.buildDirectory.dir("jpackage")
    val windows = System.getProperty("os.name").startsWith("Windows")
    val jpackage =
        javaToolchains
            .launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) }
            .map {
                it.metadata.installationPath
                    .file(if (windows) "bin/jpackage.exe" else "bin/jpackage")
                    .asFile.path
            }
    val input = packageDirectory.map { it.dir("input") }
    val mainJar = tasks.jar.flatMap { it.archiveFileName }
    val javaOptions =
        application.applicationDefaultJvmArgs +
            listOf("--enable-native-access=ALL-UNNAMED", "-Dkge.packagedProject=\$APPDIR/game")
    val mainClassName = application.mainClass
    // Replaced with the toolchain's jpackage just before running.
    executable = "jpackage"
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "--type",
                "app-image",
                "--name",
                packageName,
                "--app-version",
                "1.0",
                "--input",
                input.get().asFile.path,
                "--main-jar",
                mainJar.get(),
                "--main-class",
                mainClassName.get(),
                "--dest",
                output.get().asFile.path,
            ) + javaOptions.flatMap { listOf("--java-options", it) }
        },
    )
    doFirst {
        // jpackage does not overwrite an image.
        output.get().asFile.deleteRecursively()
        executable = jpackage.get()
    }
}
