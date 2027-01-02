# Verification

The current state only; older logs are in git history. Implemented features are listed in [CHANGELOG.md](../CHANGELOG.md).

## Project overview (January 2, 2027)

Same machine as below, driven with synthetic input on a nested X server.

- `./gradlew ktlintCheck test` and the smoke, editor and gameplay smoke runs pass.
- Scanning lists `my-game` and the sample. Opening and playing both works, as do repeated changes between overview, editor and game in one window.
- A new game with Kotlin code builds and opens its editor, and the overview closes, also when started with `./gradlew run`.
- Both example levels open in the editor, and the cube spins in Play in the one with Kotlin code.
- A compile error, an unknown behavior, a missing folder and an unsupported `project.json` are shown in the overview. Stop ends a running game.
- Not run on Windows or macOS.

## OpenGL backend removed (January 2, 2027)

Same machine as below. The Vulkan validation layer was not installed, so these runs did not check for validation messages.

- `./gradlew ktlintFormat build` passes in the engine, and `./gradlew build` in `my-game`.
- From the installed application: the game, editor and gameplay smoke runs, the sample game with 4x MSAA, a 600-frame editor soak with resizes, and `--vulkan-probe` pass. `play` with `--smoke-test` passes in `my-game`.
- Game and editor smoke screenshots at 1920×1080 are pixel-identical to those from before the removal.

## Rendering (December 29, 2026)

Linux, AMD Ryzen 7 5800X3D, AMD Radeon RX 9070 XT, RADV/radeonsi (Mesa 26.3.3), JDK 25.

- `./gradlew ktlintCheck test` passes.
- From the installed application with 4x MSAA: gameplay and editor smoke runs, a 3,000-frame soak with resizes, and `--vulkan-probe` pass with no validation message.
- Mean GPU scene time at 1280×720: 0.121 ms (4x: 0.139 ms).

## Game repository and packaging (December 31, 2026)

Same machine, with the game repository `my-game` next to the engine.

- `./gradlew build` passes in the engine and in `my-game`.
- In `my-game`, `editor`, `play` and the app from `packageApp` render 60 frames with `--smoke-test` and exit cleanly. A project exported there plays with `play -PgameProject=<folder>`.
- In the engine, `play`, `playSample` and `gameplaySmokeTest` pass and `packageApp` builds.
- A copy of `my-game` with another name and `engineDirectory` set builds its package.

## Annotations and input actions (January 1, 2027)

Same machine.

- `./gradlew build` passes in the engine and in `my-game`, whose `KtGameForge.run(args)` has no block.
- `my-game` renders 60 frames with `--smoke-test` in the editor, the game and the packaged app, and so does a copy with a system and six actions. Its system runs in the game and the packaged app.
- A duplicate behavior name fails the build and names the file, line and other class.
- A behavior whose constructor needs an object stops the start with a message that names it. A game in a subproject `app` runs and gets its own action IDs.
- In the engine, `gameplaySmokeTest`, `editorSmokeTest` and `physicsBenchmark` pass.

## Renderer features

| Feature | Status |
| --- | --- |
| Window, swapchain, resize | Supported; soak-tested on Linux |
| Textured meshes, materials, normal maps | Supported |
| Directional and point lights (up to 8), directional shadows | Supported |
| Skybox, distance fog | Supported |
| Mipmaps | GPU blits, CPU for textures with transparency |
| MSAA 2x and 4x | Supported, selection outline included |
| Alpha mask and blend | Supported |
| Selection outline, editor overlays, gizmos, HUD | Supported |
| Frustum culling, diagnostics, screenshots | Supported |
| Scene shader reload | Supported |

## Not verified

- **Platforms:** Windows and macOS (MoltenVK), including exported games and packaged app images.
- **Editor:** hands-on gestures (gizmo drag, thumbnail clicks, import forms, prefab actions, timeline, Project settings dialog) and window minimization.
- **Game:** a playtest by someone else; clicking through the title, pause, level and settings screens; rebinding and using a game's own input action; switching fullscreen, V-sync and anti-aliasing while running; settings surviving a restart.
- **Devices:** audible output, a physical gamepad, GPUs other than the one above.
- **Visuals:** shimmer and edge quality in motion.

## Known issues

- `--physics-benchmark` takes about 30 ms per step with 20 moving bodies, against 1.58 ms recorded on November 16, 2026. The cause has not been investigated.
- The editor smoke test fails with `--project`, because it expects the bundled sample scene.
- In November 2026 the test machine had a kernel oops and unexplained JDK crashes and Btrfs checksum errors. Repeat runs passed, but no memory test or scrub is recorded.
