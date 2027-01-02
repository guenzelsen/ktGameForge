# Changelog

Implemented features, newest first.

## January 2027

- Project overview at editor start: create, add, scan, open and play projects, also games with their own code; new projects start empty or with a small example level
- `@GameSystem` takes `after` and `before` with other systems instead of an `order` number; systems without a rule run by class name
- Removed the OpenGL backend and `--legacy`; Vulkan is the only renderer
- Annotation-based registration: `@GameBehavior`, `@Setting` and `@GameSystem` register a game's code at build time through KSP
- Input actions for games: an enum with `@GameInput` and `@Binding`, rebindable in the settings menu and read through `scene.actions`

## December 2026

- Games in their own repository: `includeBuild`, own behaviors and systems, behavior settings edited in the Inspector, a Gradle plugin with `editor`, `play` and `packageApp`, and a template repository
- Mipmaps, MSAA (2x, 4x), and opaque, mask and blend transparency
- Settings menu, rebindable keys, gamepad, fullscreen, V-sync, and a `jpackage` app image
- OpenAL audio: WAV and Ogg Vorbis, positional sound, volumes, level music
- Multiple levels, saved progress, Continue and New game

## November 2026

- Vulkan renderer, default for the editor and game; OpenGL through `--legacy`
- Physics rework: swept movement, stacking, pushing, kinematic movers
- Capsule character controller with slopes, steps and moving platforms
- Multi-module architecture built from separate systems
- glTF import with hierarchy, textures and reimport on file change
- Animation clips, `Animator` and a keyframe editor
- Puzzle sample with title, pause and completion screens, normal maps and fog
- ktlint

## September and October 2026

- Scene saving and loading
- Level editor: docked viewport, gizmos, undo/redo, Play mode, multi-selection
- Components, behaviors, trigger volumes, prefabs with instance overrides
- Materials, point and directional lights, shadows, shader reload
- Project folders, asset import, game export
- Editor workspace redesign

## January 2026

- Window, input, camera, textured meshes, skybox, Phong lighting
- Model loading, object hierarchy, collisions, raycasts, gravity, pickup and throwing
- First ImGui editor UI
