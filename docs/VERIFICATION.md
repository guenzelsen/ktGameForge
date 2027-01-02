# Verification

The current state only; older logs are in git history. Implemented features are listed in [CHANGELOG.md](../CHANGELOG.md).

## Latest run (December 29, 2026)

Linux, AMD Ryzen 7 5800X3D, AMD Radeon RX 9070 XT, RADV/radeonsi (Mesa 26.3.3), JDK 25.

- `./gradlew ktlintCheck test` passes.
- From the installed application with 4x MSAA: gameplay and editor smoke runs under Vulkan and `--legacy`, a 3,000-frame Vulkan soak with resizes, and `--vulkan-probe` pass with no validation message.
- Vulkan and OpenGL screenshots of sample level 2 differ by a mean of 0.26 of 255 outside the HUD.
- Mean GPU scene time at 1280×720: Vulkan 0.121 ms (4x: 0.139 ms), OpenGL 0.114 ms (4x: 0.116 ms).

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
- In the engine, `gameplaySmokeTest`, `editorSmokeTest`, `physicsBenchmark` and a `--legacy` smoke run pass.

## Feature matrix

OpenGL (`--legacy`) is frozen; new rendering features go into Vulkan only.

| Feature | OpenGL | Vulkan |
| --- | --- | --- |
| Window, swapchain, resize | Supported | Supported; soak-tested on Linux |
| Textured meshes, materials, normal maps | Supported | Supported |
| Directional and point lights (up to 8), directional shadows | Supported | Supported |
| Skybox, distance fog | Supported | Supported |
| Mipmaps | CPU | GPU blits, CPU for textures with transparency |
| MSAA 2x and 4x | Supported; selection outline stays aliased | Supported, outline included |
| Alpha mask and blend | Supported | Supported |
| Selection outline, editor overlays, gizmos, HUD | Supported | Supported |
| Frustum culling, diagnostics, screenshots | Supported | Supported |
| Scene shader reload | Supported | Supported |

ImGui translucency and text antialiasing blend in a different color space on the two backends.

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
