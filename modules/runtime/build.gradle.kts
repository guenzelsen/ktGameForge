// The runtime library a game runs on: frame loop, simulation, diagnostics, bundled resources and LWJGL natives.
val lwjglNatives = rootProject.extra["lwjglNatives"] as String

dependencies {
    // What a game compiles against.
    listOf("scene", "kernel", "platform-api", "physics-api").forEach { api(project(":$it")) }

    // Only this library and the application see the adapters and wire them together.
    listOf(
        "math",
        "graphics-api",
        "platform-glfw",
        "gameplay-api",
        "content",
        "physics",
        "input",
        "audio",
        "render-opengl",
        "render-vulkan",
        "controls",
        "gameplay",
        "editor",
    ).forEach { implementation(project(":$it")) }

    // The Core LWJGL Platform
    implementation(platform(libs.lwjgl.bom))

    // The Modules
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.glfw) // Window management
    implementation(libs.lwjgl.opengl) // The Graphics API
    implementation(libs.lwjgl.vulkan) // Experimental Vulkan backend
    implementation(libs.lwjgl.openal) // Audio output
    implementation(libs.lwjgl.stb)
    implementation(libs.lwjgl.assimp)
    implementation(libs.lwjgl.shaderc) // Runtime GLSL compilation for Vulkan shader reload

    // Native Binaries
    runtimeOnly(variantOf(libs.lwjgl.core) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.glfw) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.opengl) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.openal) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.stb) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.assimp) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.shaderc) { classifier(lwjglNatives) })

    // Math Library
    implementation(libs.joml)

    // Gui Framework
    implementation(libs.imgui.binding)
    implementation(libs.imgui.lwjgl3)
    implementation(libs.imgui.app) // Also brings the ImGui natives
}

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
