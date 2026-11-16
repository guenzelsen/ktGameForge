# Repository Guidelines

## Project Structure & Module Organization

This is a single-module Kotlin/JVM graphics engine. Source lives in `src/main/kotlin/com/kotlin/game/engine/`, grouped by responsibility: `core` starts the application, `graphics` renders, `scene` holds objects, `physics` handles collisions, and `gui` provides the editor UI. Keep new classes in the matching package. Shaders, OBJ models, and textures live in `src/main/resources/{shaders,models,textures}`. The entry point is `core/Main.kt`; focused tests live under `src/test/kotlin`.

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

Follow the official Kotlin style (`kotlin.code.style=official`): four-space indentation, `UpperCamelCase` for types, and `lowerCamelCase` for functions and properties. Match existing package names under `com.kotlin.game.engine`. Keep OpenGL resource creation and cleanup paired when adding rendering code. No formatter or lint task is configured; use IDE formatting and review the diff before committing.

Avoid magic strings and numbers. Give domain values, asset paths, serialized identifiers, and tuning constants descriptive names; use library constants for API values. Keep one top-level class or object per Kotlin file, with the file named after it. Write short, meaningful KDoc for public functions and types, describing behavior or constraints that the name alone does not explain.

## Testing Guidelines

Add tests under `src/test/kotlin` in a package mirroring production code. Name focused test classes after the subject, such as `AABBTest`, and run them with `./gradlew test`. JUnit 5 and Kotlin test are configured. There is no coverage threshold. For rendering or UI changes, also verify the behavior manually in a supported desktop environment.

## Commit & Pull Request Guidelines

Recent commits use short, descriptive subjects such as `add editor UI system` and `fix recursive aabb calculation`. Keep commits focused and use a verb-led subject. In pull requests, describe the visible behavior and relevant implementation changes, report build or test results, link related issues when applicable, and include screenshots for visual changes.
