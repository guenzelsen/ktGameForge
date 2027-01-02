pluginManagement {
    includeBuild("build-logic")
}

rootProject.name = "kt-game-forge"

// Engine modules live under modules/; the root project is the application that wires them together.
val engineModules =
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
        "runtime",
        "game-processor",
        "test-support",
    )
engineModules.forEach { module ->
    include(module)
    project(":$module").projectDir = file("modules/$module")
}
