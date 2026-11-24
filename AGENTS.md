# Repository Guidelines

## Project Structure & Module Organization

This is a multi-module Kotlin/JVM graphics engine built as a system of systems. The root project is the application (`core`, `diagnostics`, resources, distribution); engine modules live in `modules/<name>/src/main/kotlin/com/kotlin/game/engine/`, and package names do not include the module. Code is grouped by responsibility: `kernel` holds the system scheduler, events, and services; `scene` holds the world model; `physics`, `controls`, and `gameplay` are simulation systems; `graphics` (with `graphics.opengl` and `graphics.vulkan` adapters), `input`, `audio`, and `io` are adapters behind ports; `gui` is the editor; `core` is the composition root and frame loop; `diagnostics` holds smoke checks and benchmarks. Keep new classes in the matching package. Shaders, OBJ models, and textures live in `src/main/resources/{shaders,models,textures}`. The entry point is `core/Main.kt`; focused tests live under `src/test/kotlin`.

## Architecture Rules

Systems reach each other only through interfaces: import another system's `api` (or `graphics.port`/`graphics.resource`) package, never its implementation, and only `core` and `diagnostics` may import adapters. `src/test/.../architecture/ArchitectureTest.kt` enforces the layering on every `./gradlew test`; when you add a package or a dependency, update its `ALLOWED` map deliberately instead of weakening a rule. New simulation behavior is a system (`kernel.EngineSystem`) with steps in a `kernel.Phase`; see "Adding a system" in `docs/ARCHITECTURE.md`.

## Architecture Documentation

Keep `docs/ARCHITECTURE.md` up to date with every change that affects the architecture. Update it in the same change as the code when responsibilities, dependencies, runtime flow, data formats, or resource ownership change. Check the document for accuracy after other changes and update it if they make any description stale.

## Build, Test, and Development Commands

- `./gradlew build` compiles the application and runs available checks.
- `./gradlew test` runs the JUnit 5 regression tests.
- `./gradlew run` launches the demo in a desktop OpenGL environment. The entry point is `com.kotlin.game.engine.core.MainKt`; LWJGL natives are selected for Linux, macOS, and Windows.

Use the Gradle wrapper and JDK 25, as configured in `build.gradle.kts`. Run Gradle from the repository root. Assets load from the classpath; installed distributions can launch from any working directory.

## IDE Tooling (IntelliJ IDEA MCP)

The IntelliJ IDEA MCP server (`mcp__idea__*` tools) is available for this project and can be used. Prefer it where it helps: symbol and text search, file problems and linting, refactorings such as rename, formatting and import optimization, building the project, and running run configurations.

## Coding Style & Naming Conventions

Follow the official Kotlin style (`kotlin.code.style=official`): four-space indentation, `UpperCamelCase` for types, and `lowerCamelCase` for functions and properties. Match existing package names under `com.kotlin.game.engine`. Keep OpenGL resource creation and cleanup paired when adding rendering code. ktlint (`org.jlleitschuh.gradle.ktlint`, configured in `.editorconfig`) is applied to every module and checks Kotlin sources and Gradle scripts. **Before finishing any task that touches Kotlin or `.kts` files, you must run `./gradlew ktlintFormat`**, then `./gradlew ktlintCheck` must pass (fix anything it reports that cannot be auto-corrected); review the diff before committing.

Avoid magic strings and numbers. Give domain values, asset paths, serialized identifiers, and tuning constants descriptive names; use library constants for API values. Keep one top-level class or object per Kotlin file, with the file named after it. Write short, meaningful KDoc for public functions and types, describing behavior or constraints that the name alone does not explain.

## Testing Guidelines

Add tests under the module's `src/test/kotlin` in a package mirroring production code; tests that need several systems (for example a full `Simulation`) go in the root project's `src/test/kotlin`, and port fakes live in `modules/test-support`. Name focused test classes after the subject, such as `AABBTest`, and run them with `./gradlew test`. JUnit 5 and Kotlin test are configured. There is no coverage threshold. For rendering or UI changes, also verify the behavior manually in a supported desktop environment.

## Commit & Pull Request Guidelines

Recent commits use short, descriptive subjects such as `add editor UI system` and `fix recursive aabb calculation`. Keep commits focused and use a verb-led subject. In pull requests, describe the visible behavior and relevant implementation changes, report build or test results, link related issues when applicable, and include screenshots for visual changes.
