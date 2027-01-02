# KtGameForge

A multi-module Kotlin/JVM 3D engine with a level editor, a Vulkan renderer and a small puzzle game built on it.
This wiki explains how to make a game with it and how to work with the code.

## I want to …

| Goal | Page |
| --- | --- |
| Build and run the engine | [Getting started](getting-started.md) |
| Build levels and a game without code | [Make a game](make-a-game.md) |
| Wire up plates, doors and exits | [Build puzzles](puzzles.md) |
| Find where something lives | [Project layout](project-layout.md) |
| Understand a frame and a simulation step | [Core mechanics](mechanics.md) |
| Make an object do something | [Add a behavior](add-behavior.md) |
| Save a new setting on objects | [Add a component or setting](add-component.md) |
| React to a key or button | [Add an input action](add-input.md) |
| Add a whole feature area | [Add a system or module](add-system.md) |
| Change rendering or swap a technology | [Rendering and ports](rendering.md) |
| Test a change | [Testing](testing.md) |
| Finish a change | [Conventions and checklist](conventions.md) |

The detailed reference for responsibilities, data formats and resource ownership is
`docs/ARCHITECTURE.md` in the repository. The wiki is the how-to; that file is the specification.

!!! note "Work in progress"
    The engine changes file formats without backward compatibility. Older projects, scenes and prefabs are
    rejected with an error.
