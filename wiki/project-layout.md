# Project layout

```text
src/main/kotlin     application: only core/Main.kt
src/test/kotlin     tests that need several systems, ArchitectureTest, sample generator
modules/<name>      one Gradle module per engine part
modules/runtime     frame loop, diagnostics, bundled scenes, assets and shaders
modules/game-processor  turns annotations in a game's code into its module, at build time
build-logic         Gradle plugin: JVM flags, annotation processing, editor, play and packageApp
samples/linked-rooms  a portable two-level project
docs                ARCHITECTURE.md, VERIFICATION.md
```

All code is under the package `io.github.guenzelsen.ktGameForge`. **Package names do not contain the module name**:
`modules/content` holds the packages `io`, `document`, `assets` and `persistence`.

## Where does my code go?

| If it is about … | Module | Package |
| --- | --- | --- |
| Scheduling, events, services | `kernel` | `kernel` |
| Vectors, bounds, rays, camera | `math` | `math` |
| Objects, components, scene settings | `scene` | `scene` |
| Loading, saving, importing | `content` | `io`, `document`, `assets`, `persistence` |
| Collision and the character | `physics` (contract: `physics-api`) | `physics`, `physics.api` |
| Camera, player input, pickup | `controls` | `controls` |
| Game rules, HUD, menus | `gameplay` (contract: `gameplay-api`) | `gameplay`, `gameplay.api` |
| Editor panels and gizmos | `editor` | `gui` |
| Renderer contracts | `graphics-api` | `graphics.port`, `graphics.resource` |
| Vulkan / OpenGL | `render-vulkan` / `render-opengl` | `graphics.vulkan`, `graphics.opengl` |
| Window, input, audio contracts | `platform-api` | `platform.api`, `input.api`, `audio.api` |
| Frame loop, wiring the systems | `runtime` | `core`, `diagnostics` |
| Choosing the adapters at startup | `runtime` | `core` (`KtGameForge`) |
| Test fakes | `test-support` | `testing` |

## Layering rule

A system reaches another system only through its `api` package (or `graphics.port` / `graphics.resource`),
never its implementation. Only `core` and `diagnostics` may import adapters.

This is enforced twice: by Gradle module dependencies, and by
`src/test/kotlin/io/github/guenzelsen/ktGameForge/architecture/ArchitectureTest.kt`, which lists in `ALLOWED` what
each package may import.

If that test fails, fix the dependency. Change `ALLOWED` only when you deliberately add a package or a
dependency.
