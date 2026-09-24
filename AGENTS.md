# Repository Guidelines

## Project Structure & Module Organization

This is a single-module Kotlin/JVM graphics engine. Source lives in `src/main/kotlin/com/kotlin/game/engine/`, grouped by responsibility: `core` starts the application, `graphics` renders, `scene` holds objects, `physics` handles collisions, and `gui` provides the editor UI. Keep new classes in the matching package. Shaders, OBJ models, and textures live in `src/main/resources/{shaders,models,textures}`. The entry point is `core/Main.kt`; there is currently no `src/test` tree.

## Build, Test, and Development Commands

- `./gradlew build` compiles the application and runs available checks.
- `./gradlew test` runs the Gradle test task; no test cases are currently present.
- `./gradlew run` is the intended local launch command. It needs a desktop OpenGL environment. The current `application.mainClass` value is `MainKt`, while the packaged entry point is `com.kotlin.game.engine.core.MainKt`; correct that setting before relying on `run`. Runtime native dependencies are currently declared for Windows.

Use the Gradle wrapper and JDK 25, as configured in `build.gradle.kts`. Run from the repository root because some model and texture paths are relative to it.

## Coding Style & Naming Conventions

Follow the official Kotlin style (`kotlin.code.style=official`): four-space indentation, `UpperCamelCase` for types, and `lowerCamelCase` for functions and properties. Match existing package names under `com.kotlin.game.engine`. Keep OpenGL resource creation and cleanup paired when adding rendering code. No formatter or lint task is configured; use IDE formatting and review the diff before committing.

## Testing Guidelines

Add tests under `src/test/kotlin` in a package mirroring production code. Name focused test classes after the subject, such as `AABBTest`, and run them with `./gradlew test`. There is no coverage threshold or test framework dependency yet; add an appropriate dependency when introducing the first tests. For rendering or UI changes, also verify the behavior manually in a supported desktop environment.

## Commit & Pull Request Guidelines

Recent commits use short, descriptive subjects such as `add editor UI system` and `fix recursive aabb calculation`. Keep commits focused and use a verb-led subject. In pull requests, describe the visible behavior and relevant implementation changes, report build or test results, link related issues when applicable, and include screenshots for visual changes.
