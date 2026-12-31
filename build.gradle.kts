plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
    application
}

// A game that includes this build depends on modules by these coordinates.
allprojects {
    group = "io.github.guenzelsen"
    version = "1.0-SNAPSHOT"
}

kotlin {
    jvmToolchain(25)
}

repositories {
    mavenCentral()
}

val lwjglNatives =
    when {
        System.getProperty("os.name").startsWith("Linux") ->
            if (System.getProperty("os.arch") == "aarch64") "natives-linux-arm64" else "natives-linux"
        System.getProperty("os.name").startsWith("Mac") ->
            if (System.getProperty("os.arch") == "aarch64") "natives-macos-arm64" else "natives-macos"
        System.getProperty("os.name").startsWith("Windows") -> "natives-windows"
        else -> error("Unsupported operating system: ${System.getProperty("os.name")}")
    }

extra["lwjglNatives"] = lwjglNatives

// Shared by every engine module: Kotlin/JVM, JUnit tests and ktlint.
subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "java-library")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    repositories { mavenCentral() }
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> { jvmToolchain(25) }
    dependencies {
        add("testImplementation", kotlin("test"))
        add("testImplementation", rootProject.libs.junit.jupiter)
        add("testRuntimeOnly", rootProject.libs.junit.platform.launcher)
    }
    tasks.withType<Test> {
        useJUnitPlatform()
        jvmArgs("--enable-native-access=ALL-UNNAMED")
    }
}

dependencies {
    // The application is only the entry point of the runtime library.
    implementation(project(":runtime"))

    // The tests here span several systems, so they see the rest of the engine too.
    listOf(
        "kernel",
        "math",
        "graphics-api",
        "platform-api",
        "gameplay-api",
        "scene",
        "physics-api",
        "physics",
        "audio",
        "controls",
        "content",
        "gameplay",
        "input",
        "render-opengl",
        "render-vulkan",
        "editor",
        "test-support",
    ).forEach { testImplementation(project(":$it")) }
    testImplementation(platform(libs.lwjgl.bom))
    testImplementation(libs.lwjgl.core)
    testImplementation(libs.lwjgl.glfw)
    testImplementation(libs.imgui.binding)
    testImplementation(libs.joml)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

application {
    mainClass.set("io.github.guenzelsen.ktGameForge.core.MainKt")
    // LWJGL and imgui load native libraries, which a later JDK blocks without this flag.
    applicationDefaultJvmArgs =
        listOfNotNull(
            "--enable-native-access=ALL-UNNAMED",
            "-XstartOnFirstThread".takeIf { System.getProperty("os.name").startsWith("Mac") },
        )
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
    mainClass.set("io.github.guenzelsen.ktGameForge.sample.SampleGenerator")
    args(
        layout.projectDirectory
            .dir("samples/linked-rooms")
            .asFile.path,
    )
    dependsOn("testClasses")
}

// Native app image for this platform, with its own Java runtime and one game project (-PgameProject=<folder>).
val packageName = "kt-game-forge"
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
    val javaOptions = application.applicationDefaultJvmArgs + "-Dkge.packagedProject=\$APPDIR/game"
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
