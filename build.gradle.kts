plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
    application
    // JVM flags and the editor, play and packageApp tasks, shared with game repositories.
    id("io.github.guenzelsen.kt-game-forge")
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
    // The annotated classes in the tests become a module that KtGameForge.run finds like a game's.
    kspTest(project(":game-processor"))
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
}

// The engine's own editor, play and packageApp tasks use the sample game.
ktGameForge {
    gameDirectory.set(layout.projectDirectory.dir("samples/linked-rooms"))
}

// KSP writes its code into source sets, which ktlint would check.
ktlint {
    filter { exclude { it.file.startsWith(layout.buildDirectory.get().asFile) } }
}

// The plugin is an included build, which the engine's checks do not reach by themselves.
listOf("check", "ktlintCheck", "ktlintFormat").forEach { taskName ->
    tasks.named(taskName) { dependsOn(gradle.includedBuild("build-logic").task(":$taskName")) }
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
