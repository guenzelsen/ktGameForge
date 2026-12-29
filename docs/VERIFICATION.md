## Milestone 23: mipmaps, anti-aliasing and transparency (December 29, 2026)

Linux (AMD Radeon RX 9070 XT, RADV/radeonsi, Mesa 26.3.3). Khronos validation was loaded from the copy in the Steam runtime through a temporary manifest.

**Automated.** `./gradlew ktlintCheck test` passes. New tests cover the mip chain (sizes, linear-light and alpha-weighted averaging, odd sizes, cut-out coverage, normal renormalization), the blend draw order, the anti-aliasing setting and `--msaa`, and glTF alpha import.

**Smoke runs** from the installed application, all with 4x and no validation message: gameplay smoke and editor smoke under Vulkan and `--legacy`, a 3,000-frame soak with Vulkan resizes (7 Play, 6 shader reloads, 6 reimports), and `--vulkan-probe`. A temporary hook, removed afterwards, switched between off, 2x and 4x every 20 frames in the game and editor under Vulkan with synchronization validation (with resizes in the editor) and in the OpenGL editor; all shut down cleanly.

**Comparison.** Level 2 of the sample at 1280×720, seen from its spawn through the cut-out fence and past the glass pane: [Vulkan](screenshots/milestone-23/vulkan-4x.png), [OpenGL](screenshots/milestone-23/opengl-4x.png). Outside the HUD the mean difference is 0.26 of 255 and 0.4% of pixels differ by more than 8. Getting there took three fixes: OpenGL now blends in linear light and filters colour textures as sRGB, as Vulkan does, and Vulkan no longer lights normal maps inverted.

GPU scene time, mean of 300 frames at 1280×720:

| Backend | Off | 4x |
| --- | --- | --- |
| Vulkan | 0.121 ms | 0.139 ms |
| OpenGL | 0.114 ms | 0.116 ms |

**Vulkan blits.** A screenshot with blitted mipmaps differs from the CPU-built one by a mean of 0.005 of 255, without validation messages under synchronization validation. With the sample's textures upscaled to 4096×4096, mip building and upload (decoding excluded) took 14–38 ms per opaque texture with blits and 202–528 ms on the CPU. The 4096×4096 cut-out fence, which stays on the CPU, took about 320 ms. These CPU figures predate the review fixes below. The CPU fallback for a format without blit support has not run, as the test device supports it.

**Review fixes.** `MipChain` now weights odd sizes by area, raises cut-out alpha itself instead of in the shaders, fills transparent texels with nearby colour and works on rows in parallel: a synthetic 4096×4096 cut-out took about 690 ms on the first call of a run and 160–200 ms afterwards, without decoding and upload. Materials that ignore alpha have their own copy of a texture. New tests cover these, reimport of both copies, and a failed anti-aliasing change. With validation, the game and editor smoke runs at 4x and a 1,000-frame soak with resizes gave no message; `--legacy` game and editor smoke runs passed. A temporary hook, removed afterwards, made the switch to 4x fail after the new pass and target were created: the game and editor kept rendering without multisampling and shut down cleanly. The same was done for `--legacy`, with 4x failing on the first frame and when changed later, and for Vulkan with 4x failing only at the full window size, under validation.

**Not verified.** The Smooth filtering box freeing the previewed texture, minimizing a `--legacy` window, shimmer and edge quality in motion, the anti-aliasing buttons in the settings menu, the alpha controls in the inspector, the Smooth filtering box, other GPUs, and macOS and Windows.

## Review fixes for levels and saves (December 22, 2026)

`./gradlew test ktlintCheck` passes with 225 tests. New `GameDirectorTest` cases cover a level whose assets fail to load (the running level, its checkpoint and the save stay), a failed save write that is retried after a delay and on closing, a checkpoint reached in the last step before pausing or closing, pausing in the frame that reports completion, closing after a completed level or game, and dismissing a level error by cancelling, resuming or restarting. `ProjectLevelsTest` covers removing several missing levels one at a time and rejecting an invalid scene as an added or first level, rejecting null fields, and keeping the old values when `project.json` cannot be written. Reporting an unreadable `scenes/` folder in the Project settings dialog has no automated check. From the installed application, the gameplay smoke test (Vulkan and `--legacy`), the sample project's game smoke test and the editor smoke test (both Vulkan) passed; none created a save folder. The load-error text on the new-game confirmation and completion screens has no automated check and was not viewed in a desktop session.

## Removal of old-format support (December 22, 2026)

Scene versions 1–3, flat components, and project documents without an ID or level list are now rejected. The bundled scenes, the crate prefab and one sample model prefab were converted with the old reader before it was removed. `./gradlew build ktlintCheck` passes with 213 tests. From the installed application, under Vulkan and `--legacy`, the editor smoke test, the gameplay smoke test and both sample levels drew the same draw and triangle counts as before the conversion (12/1234, 21/252, 55/606, 107/1276), with matching collider overlap counts for the bundled scenes. An export of the sample also loaded and rendered. No old-format user project was tried beyond the rejection tests.

## Milestone 20: levels and saved progress (December 22, 2026)

Linux (AMD Radeon RX 9070 XT, RADV/radeonsi). Khronos validation was not enabled.

**Automated.** `./gradlew test ktlintCheck` passes with 213 tests. `GameDirectorTest` exports the sample and drives it as the menus do, with saves in a temporary folder: level completion, restart after a transition, Continue in a second scene instance at the level 2 checkpoint, removal of the save after the last level, the New game confirmation, a damaged save, and a missing level and checkpoint. `GameSavesTest`, `ProjectLevelsTest` (rejected documents, multi-level export and validation), `GameFlowTest` and the playthrough tests cover the rest.

**Smoke runs** passed from the installed application: the exported sample under Vulkan and `--legacy`, its level 2 through `--scene`, the gameplay smoke test under both backends, and the editor smoke test on the bundled scene under both backends. No save folder was created by them. The editor smoke test fails when given `--project`, both before and after this change, because it expects the bundled sample scene.

**Live level switch and screens.** With temporary hooks, removed afterwards, the game smoke run switched from level 1 to level 2 at frame 20 and restarted it at frame 40 under Vulkan and `--legacy`; both ended in room 3 with the 107 draws of a direct load and shut down cleanly. Screenshots of the title (with a save), pause, level-complete and new-game confirmation screens and of the Project settings dialog were reviewed. The hooks called the director directly, so no button was clicked.

**Not verified.** Clicking through the title, Continue, New game and level-complete screens in a desktop session, and using the Project settings dialog: smoke runs skip the title screen and never save.

## Milestone 15 baseline — November 16, 2026

`PhysicsSystemTest` reproduces the rollback-based movement in `PhysicsSystem` before any behavior change. Each case runs at 30, 60 and 144 Hz render rates through `FixedStepClock`.

| Case | Result before the fix |
| --- | --- |
| Crate thrown at 120 units/s at a 0.1-unit wall | Fails: tunnels through the wall (steps are about 2 units). |
| Crate dropped from 6 units | Fails: rests 0.005 above the floor (`0.50499773` against `0.5`). |
| Three-crate stack | Fails: crate 1 rests at `1.505` against `1.5`; contacts leave a gap. |
| Crate on a pressure plate | Passes: trigger overlap events do not depend on the movement code. It stays as a regression guard. |

After the swept movement, bottom-up ordering, pushing, sleeping and kinematic bodies, all of these pass at 30, 60 and 144 Hz, together with push, sleep/wake, kinematic carry and push, and scene version 4 tests. The full suite, including the linked-rooms playthrough on the version 4 sample, passes.

Movement-query cost (`--physics-benchmark`, 1,000 spaced static colliders plus 20 moving bodies, Linux amd64, Java 25, 16 CPUs): a scene step with 20 moving bodies took 4.70 ms with the linear scan and 1.58 ms with `SpatialIndex`. A raycast over 1,020 objects costs 0.17 ms and runs once per frame, so raycasts stay linear. The single `isColliding` probe (0.016 ms) exits on its first hit and does not represent the scan cost. The broad-phase overlap pass is unchanged at about 0.74 ms against 1.12 ms brute force.

## Milestone 14 completion — November 13, 2026

Machine: Linux x86_64, AMD Ryzen 7 5800X3D, AMD Radeon RX 9070 XT. Vulkan uses Mesa RADV 26.2.6 (device API 1.4.354, loader 1.4.363); OpenGL uses radeonsi, OpenGL 4.6, Mesa 26.2.6. Microsoft OpenJDK 25.0.4.1. Validation runs load `VK_LAYER_KHRONOS_validation` through a temporary local manifest that is not part of the distribution. Every smoke run calls `checkError()` each frame, which fails on any validation error.

**Build and tests.** `./gradlew build installDist --offline` passed with 78 tests. New tests cover shared light selection and shadow projection (`SceneLightingTest`), the std140 `Frame` uniform layout (`VulkanFrameUniformsTest`), depth-stencil format fallback, and frame-time percentiles.

**Vulkan, run with validation from an installed distribution copied to `/tmp` and a linked-rooms export in `/tmp`:**
- `--game --smoke-test --gameplay-smoke-test` passed. This covers the imported texture, prefab, pickup and drop, plate, door, exit, restart, and scene shader reload: shaderc rejects invalid GLSL, the previous pipeline keeps rendering, and the packaged sources then reload.
- `--game --smoke-test` on the exported linked-rooms project passed.
- `--editor-smoke-test --vulkan-resize-smoke` passed, including swapchain recreation at 1024×576 and 1280×720.
- `--vulkan-probe` passed its three 60-frame passes.
- The same game, gameplay, and editor/resize runs also passed with synchronization validation (`VK_KHRONOS_VALIDATION_VALIDATE_SYNC=true`).

**Soak run.** `--soak-test --vulkan-resize-smoke --frame-samples=40000` ran the editor on the exported project with validation for 254 s and 40,010 frames. It performed 84 Play, 83 Stop, 83 scene shader reloads, and 83 reimports of the imported OBJ panel, with about 2,000 swapchain recreations from resizes every 40 frames. It reported no validation messages and shut down cleanly. Process RSS was 727 MiB at frame 12,000 and 734 MiB at frame 36,000; the validation layer accounts for much of the total.

An earlier soak attempt stopped after 19,965 frames when its window received a close request; nothing in the soak path requests a close, and the repeat run did not reproduce it.

**Linked-rooms playthrough.** Completing both rooms, restarting from the checkpoint, and exiting are covered by the backend-independent exported-project regression test. The Vulkan runs render and simulate that exported project; no scripted input drives a full playthrough through a window.

**OpenGL regression.** `--legacy --editor-smoke-test`, `--game --smoke-test --gameplay-smoke-test`, and the linked-rooms game smoke all passed. Draw and triangle counts are unchanged from the previous OpenGL measurements.

**Screenshot comparison.** Same scene, spawn camera, window size, and V-sync on (`--vsync` for OpenGL, FIFO for Vulkan):

| Capture | Mean abs. difference | Max | Pixels > 8/255 off |
| --- | --- | --- | --- |
| Exported linked-rooms game, 1280×720 | 0.575/255 | 56 | 0.69% |
| Exported linked-rooms game, 1920×1080 | 0.481/255 | 56 | 0.31% |
| Bundled pressure-plate game (directional + point light, shadows), 1280×720 | 0.563/255 | 56 | 0.64% |
| Editor on `sample.scene.json` (skybox, selected cactus outline), 1280×720 | 1.038/255 | 74 | 4.90% |

I inspected each pair visually. Lighting, specular highlights, the point-light falloff, PCF shadow edges, skybox face orientation, and the orange selection outline match. The remaining differences have three sources:
- 8-bit rounding: OpenGL encodes sRGB in its shader, while Vulkan encodes in hardware.
- A ±1 step on the clear colour.
- ImGui: text antialiasing and translucent gizmo/grid fills blend differently, because the Vulkan GUI blends on an sRGB swapchain and OpenGL blends sRGB values directly. This accounts for most of the editor difference.

The skybox filters in linear space on Vulkan and in sRGB space on OpenGL. This is not visible at the tested magnification.

**Timing.** Exported linked-rooms game, spawn camera, 600 measured frames after 10 warmups, V-sync on. A camera turned by real mouse input invalidated one Vulkan run, which was repeated.

| Backend, size | Frame interval mean / p95 / p99 | CPU frame mean / p50 / p95 | GPU scene mean | Process RSS |
| --- | --- | --- | --- | --- |
| OpenGL 1280×720 | 4.167 / 4.312 / 4.510 ms | 0.531 / 0.322 / 0.794 ms | 0.038 ms | 281.8 MiB |
| Vulkan 1280×720 | 4.161 / 4.495 / 4.933 ms | 0.306 / 0.197 / 0.752 ms | 0.044 ms | 269.7 MiB |
| OpenGL 1920×1080 | 4.180 / 4.329 / 4.618 ms | 0.704 / 0.333 / 0.843 ms | 0.055 ms | 287.9 MiB |
| Vulkan 1920×1080 | 4.163 / 4.455 / 4.889 ms | 0.300 / 0.195 / 0.694 ms | 0.064 ms | 285.0 MiB |

How to read these numbers:
- Both backends are display-bound at about 240 Hz.
- OpenGL CPU means include single 72 ms and 166 ms stalls; the medians are the better comparison.
- GPU time covers different work on each backend: the OpenGL `GL_TIME_ELAPSED` query brackets `render()`, while the Vulkan timestamps bracket the shadow and scene passes. Both stay below 0.1 ms for this 49-draw scene.
- These results do not show a meaningful performance difference in either direction.

**Host stability.** During this session the host had a kernel NULL-pointer oops in `zs_malloc` (zram, in `kswapd0`) that froze the desktop. Separately, the Gradle daemon and one OpenGL smoke JVM each crashed with SIGSEGV inside JDK code (`StringConcatHelper`, `Symbol::as_klass_external_name`). None of these faults are in engine or driver frames, and repeat runs passed. Together with the earlier JVM and Btrfs checksum faults recorded under milestone 10, they point to a host problem, such as memory, that should be checked before relying on this machine.

**Hands-on checks.** The user waived the hands-on checks for milestones 10 and 14: mouse/keyboard editor gestures, gizmo drag, thumbnail clicks, manual import and prefab work, actual window minimization, and audible speaker output. They remain unverified. macOS (MoltenVK) and Windows desktop runs remain unverified.

## Milestone 11 completion — October 12, 2026

The final `build installDist --offline --no-daemon` passed, including the regression suite, using the cached Gradle 9.7.1 distribution with Java 21 running Gradle and the configured JDK 25 toolchain. The installed Linux editor passed `--editor-smoke-test` at 1280×720 and at 1920×1080 and 1280×720 with `--ui-scale=2`. Each 60-frame run reported create, duplicate, delete, import, undo/redo, save round trip, Play/Pause/Step/Stop, viewport selection, and clean shutdown. Linked-rooms visual smoke passed at 1280×720 and 1920×1080 at 100%, and at 1920×1080 at 150% and 200%, plus 1280×720 at 200%.

I reviewed the [before](screenshots/milestone-11/before-1280x720.png) and [after](screenshots/milestone-11/after-1280x720.png) 1280×720 captures and the [before](screenshots/milestone-11/before-1920x1080.png) and [after](screenshots/milestone-11/after-1920x1080.png) 1920×1080 captures. The earlier 1280×720 hierarchy and viewport controls clipped; the new primary controls fit, and the scene remains the central pane. The [150%](screenshots/milestone-11/scale-150-1920x1080.png) and [200%](screenshots/milestone-11/scale-200-1920x1080.png) captures at 1920×1080 and the [200% narrow capture](screenshots/milestone-11/scale-200-1280x720.png) show scaled text, controls, and scene image. The 200% narrow layout stacks hierarchy actions and keeps playback and transform controls visible.

The user accepted the hands-on editor checks for milestone 11. Scripted checks provide direct evidence for import, selection, history, save round trip, and playback at the tested sizes; screenshot review covers layout and scaling. This session did not independently observe individual clicks on the new menus, Reset Layout, confirmation dialogs, keyboard focus, mouse capture, or an in-process window resize. The scale screenshots use `--ui-scale` to force a startup content scale rather than changing the desktop display setting.

## Milestone 11 first design pass — October 10, 2026

`./gradlew build installDist --offline --no-daemon` passed. The editor integration smoke check passed create, duplicate, delete, import, undo/redo, save round trip, Play/Pause/Step/Stop, and viewport selection at 1280×720. The exported linked-rooms project completed 60-frame visual smoke runs at 1280×720 and 1920×1080 without reported OpenGL errors. Screenshots were reviewed: [prior 1920×1080 workspace](screenshots/milestone-11/before-1920x1080.png), [new 1280×720 workspace](screenshots/milestone-11/after-1280x720.png), and [new 1920×1080 workspace](screenshots/milestone-11/after-1920x1080.png). Primary toolbar controls fit at both sizes, and the scene remains the largest pane. The prior 1280×720 workspace was not captured.

The scripted integration test does not click the new menus, Reset Layout, asset previews, or confirmation controls. Hands-on import, selection, inspector editing, keyboard focus, mouse capture, save/reopen, and Play/Stop in the redesigned UI remain open. Display scaling at 150% and 200%, including picking after resize, remains unverified. The first font-loading implementation crashed because imgui-java retained a pointer to a Java byte array; loading the bundled font from a temporary file resolved the crash in the subsequent desktop runs.

## Milestone 10 — October 10, 2026

October 10 follow-up: `./gradlew build --offline --no-daemon` passed. A fresh export to `/tmp/kge-m10-check-20261010` opened from `/tmp` in both installed game and editor modes; each rendered 60 frames, reported no OpenGL errors, and shut down cleanly. The captured game and editor screenshots show the linked-rooms scene, HUD, hierarchy, and imported panel. A direct `AudioPlayer` check opened and started `audio/door.wav` through the available PipeWire/PulseAudio device with no reported error. These checks do not establish that sound was heard through speakers or exercise manual import, prefab, editing, and Play/Stop controls. The final roadmap item remains open for those hands-on checks.

`samples/linked-rooms` contains two linked instances of the puzzle room, an imported OBJ/MTL/diffuse texture, a checkpoint, an exit, and two saved objectives. The first room and second room have separate plate-to-door IDs. Export validation checks catalog files, OBJ dependencies, linked prefab files, broken component targets, and objective door IDs. The automated exported-project test copies only reachable assets, reopens the result, solves both rooms, reaches the checkpoint and exit, rebuilds puzzle state, and completes room 2 again from the checkpoint.

The final 62-test suite and `build installDist` passed after the objective editor controls and shared-door regression test were added. Gradle ran on system Java 21 with Serial GC and two active processors; compilation and application launch continued using the configured JDK 25 toolchain. `./gradlew run --args=--smoke-test` rendered 60 frames, and the installed launcher rendered 60 frames on three consecutive runs with Microsoft JDK 25. Earlier runs crashed inside the Microsoft and Temurin JDK 25 VMs, including a Gradle daemon before project code executed. A cached LWJGL Assimp native JAR had failed its ZIP integrity check; it was replaced and now passes. Btrfs also logged checksum failures for that JAR's inode and has a large historical corruption counter. The later checks passed after a system restart on kernel 7.2.9, but the underlying host issue has not been established, so another-machine verification remains useful.

The installed launcher exported the sample from its source folder to `/tmp/kge-linked-rooms-export`. From `/tmp`, the installed Linux game loaded that export, rendered 60 frames without reported OpenGL errors, and shut down cleanly. Its screenshot was visually inspected: the HUD objective, crate, plate, gate, and room render. The installed editor also reopened the export from `/tmp`, rendered 60 frames, and shut down cleanly; its screenshot shows both linked rooms and the imported panel. These checks do not simulate mouse editing or audible speaker output.

On the Linux machine described below, the exported game's 50 measured frames after 10 warmups averaged 6.063 ms (p95 6.339 ms), with 3.748 ms CPU frame work, 0.459 ms physics, 49 scene submissions, 538 triangles, one culled object, and 126 overlap candidates. The exported editor averaged 4.150 ms (p95 4.208 ms), with 3.604 ms CPU frame work, 50 submissions, 540 triangles, and no simulation physics in Edit mode. The 520-object editor benchmark measured 0.155 ms per committed property edit and 26.55 MiB for retained history snapshots. Measurements are startup samples, not long-running GPU timings. Windows/macOS desktop runs, hands-on editor gestures, and audible output remain unverified because no matching desktop machines or human interaction checks were available in this session.

## Milestone 9 — September 29, 2026

`./gradlew build --offline --no-daemon` passed with linked prefab regression tests. Tests cover two isolated door/plate instances, per-property material overrides, source propagation, component/object addition and removal, project relocation, legacy flat component migration, revert, apply-to-source conversion, unpack, scene JSON round-trip, undo, and Play/Stop. `./gradlew run --args=--editor-smoke-test --offline --no-daemon` passed all editor assertions, rendered 60 frames without an OpenGL error, and shut down cleanly. The new prefab buttons and object picker still need hands-on mouse verification.

## Milestone 8 — September 28, 2026

`./gradlew test --offline --no-daemon` passed, including grouped edit, preserve-world reparent, and saved/untitled recovery tests. `./gradlew run --args=--editor-smoke-test --offline --no-daemon` passed 60 frames and the existing editor integration assertions with no OpenGL errors. The new hierarchy drag, shortcut capture, recovery prompt, and layout persistence controls still need hands-on mouse/keyboard verification.

`./gradlew run --args=--editor-benchmark --offline --no-daemon` created 20 rooms with 25 child props each (520 objects total), warmed up ten edits, then measured 50 committed property edits. Mean commit time was 0.151 ms; 60 retained undo snapshots used approximately 26.54 MiB of UTF-16 JSON strings. Machine: Linux amd64, Java 25.0.4.1, 16 logical CPUs. This measures serialization and history retention without GPU rendering or pointer interaction; it does not justify replacing snapshot undo.

# Roadmap verification — September 27, 2026

## Milestone 7 — September 28, 2026

`./gradlew build --offline --no-daemon` passed with project, import, reimport, relocation, and legacy-scene tests. `./gradlew run --args=--editor-smoke-test --offline --no-daemon` passed 60 frames and all existing editor assertions. The installed Linux launcher loaded a project containing a textured OBJ, MTL and diffuse PNG from `/tmp`, drew the model, and shut down after 60 frames without OpenGL errors. The same project was copied to a second `/tmp` directory and passed the same packaged smoke run. The project run reported one draw and two triangles. Automated tests cover missing diffuse dependencies, duplicate source filenames, stable IDs after catalog rename, failed/changed-mesh reimport, version 1 classpath references, and relocated project reopening. Hands-on use of the new project and import buttons, macOS/Windows runtime checks, and texture visual inspection remain unverified.

Target: Linux x86_64, AMD Ryzen 7 5800X3D (16 logical CPUs), AMD Radeon RX 9070 XT, Mesa 26.2.3, OpenGL 4.6, Microsoft OpenJDK 25.0.4.1. Desktop resolution: 1920×1080. V-sync requested; measured presentation rate depends on the compositor/display.

## Checks

- `./gradlew build installDist --offline --no-daemon`: compile, regression tests, ZIP/TAR distributions and installed application.
- Installed launcher from `/tmp` with `--smoke-test --gameplay-smoke-test --game`: imported diffuse texture, prefab instantiation, pickup distance, pickup/drop, pressure plate, door opening, exit completion, Play/Stop restoration, restart, failed shader reload followed by successful recovery. Then 60 frames, OpenGL error checks and clean shutdown.
- Installed launcher from `/tmp` with `--smoke-test --editor-smoke-test`: original version 1 scene migration, create/import/duplicate/delete, undo/redo, save round trip, Play/Pause/Step/Stop and viewport selection. Then 60 frames and clean shutdown.
- Game and editor screenshots inspected. HUD placement is fixed so saved window positions cannot hide it.
- Audio effects are dispatched during puzzle completion. Java Sound playback is implemented and closes clips on shutdown; audible speaker output was not independently verified. An unavailable sound device is reported without blocking gameplay.
- macOS and Windows desktop interaction remain unverified; the build matrix produces platform-specific distributions. Mouse/keyboard smoke coverage is partial; the puzzle integration check drives the same interaction/simulation APIs directly.

## Measurements

Bundled `scenes/pressure-plate.scene.json`: 11 cube meshes, 13 scene objects, one dynamic crate, two trigger volumes, one directional and one point light. 2048² directional shadow map, 25-unit half-width, 3×3 shadow filtering. Measurements exclude the first ten frames and cover the next fifty; these are a startup baseline, not a long-running GPU benchmark.

A packaged game run measured 4.140 ms mean frame interval, 4.581 ms p95, 3.497 ms CPU frame work, and 0.077 ms scene physics. At the starting camera: 21 scene submissions, 252 triangles (including the shadow pass), one camera-culled mesh, 38 overlap candidates. ImGui submissions are excluded. Physics time covers scene simulation; player movement is included in overall CPU frame work.

`./gradlew run --args=--physics-benchmark --offline --no-daemon` creates 1,000 colliders on a 100×10 grid, warms up twenty iterations, and measures one hundred iterations. Brute-force cached bounds: 1.143 ms and 499,500 checks. Sweep-and-prune including world-bound rebuilding: 0.700 ms and 4,500 checks. Randomized regression tests compare sweep results to brute force, including mirrored/rotated bounds and changing sweep order.

Sweep-and-prune accelerates overlap/event pair detection. Motion resolution still queries colliders directly and uses discrete axis movement; it is not a continuous rigid-body solver. Dense overlapping scenes can still produce quadratic pair counts.

With only 21 scene submissions in the demo there is no evidence that draw-call overhead warrants instancing. Instancing remains a conditional optimization, not an unfinished demo requirement.

## Review findings fixed

1. Gameplay: preserve collider centers for imported meshes; track held crates entering triggers so dropping inside a plate activates it; remap prefab/duplicate behavior targets; combine multiple plates controlling one door; pair lifecycle destruction with scene replacement.
2. Rendering: inverse-transpose normals; restore framebuffer and viewport after shadows; free failed shader/program allocations; keep the previous shader after errors; decode texture, tint and light colors consistently; avoid singular transforms in rendering.
3. Compatibility and packaging: migrate moving version 1 hierarchies into a combined collider and preserve their light; retain material components on asset insertion; keep overlap pair identity stable; prevent hidden HUD placement; reject invalid component data; preserve defaults for minimal object JSON.

## Vulkan prototype and feature matrix — October 14, 2026

The installed launcher run from `/tmp` passed on Linux with AMD Radeon RX 9070 XT (RADV GFX1201), Mesa RADV 26.2.4-arch3.1, device API 1.4.354, and loader API 1.4.363. The probe requests Vulkan 1.0, GLFW's window-system instance extensions, and `VK_KHR_swapchain` on a graphics/presentation queue. A temporary `VK_LAYER_PATH` pointing to an existing Khronos validation layer enabled `VK_LAYER_KHRONOS_validation` and `VK_EXT_debug_utils`. The prototype presented 60 textured mesh and ImGui frames at 640×480, recreated its FIFO swapchain, render targets and GUI after resizing to 800×600, and presented another 60 frames. It then attempted iconification, called restore, recreated those resources, and presented 60 more frames. GLFW reported `GLFW_ICONIFIED=false`, so this did not verify real minimization. Each pass submitted 297 ImGui draw commands. There were zero validation errors, and shutdown completed cleanly. The layer manifest is local test setup and is not part of the distribution.

The scene mesh uses a 2×2 sampled checker texture, a D32 depth attachment, keyboard-controlled camera, and an offscreen color image sampled by a dockable ImGui panel. The renderer uses imgui-java's GLFW platform backend plus a local Vulkan draw-data renderer; shader sources compile reproducibly with `scripts/compile-vulkan-shaders.sh`, and the installed runtime reads packaged SPIR-V. Font upload, clipped indexed drawing, and image descriptors passed the validation run. The [640×480 Vulkan scene capture](vulkan-prototype-scene.png) was visually inspected: a checker quad and a cube uploaded from shared `MeshData` have separate world transforms and sampled textures, correct depth, colors, and upright image orientation. The cube samples a bundled PNG decoded through STB from the installed distribution; its descriptor is explicitly retired before the texture is released. The probe constructs both draws as `Scene`/`GameObject` nodes with `MeshRenderer` components, and the Vulkan draw collector selected both objects. The cube’s component tint was visibly applied to its packaged PNG material. The capture reads the offscreen scene and excludes ImGui chrome. Hands-on input, an ImGui screenshot, minimization, and sustained resizing remain unverified. Resize and restore recreate after bounded runs; they do not yet exercise recreation during a continuous editor session.

At the October 14 window/GUI boundary change, `./gradlew build` passed. The OpenGL `--editor-smoke-test --window=1280x720` passed its editing and Play/Stop assertions, rendered 60 frames without a reported OpenGL error, and shut down cleanly. This confirmed the editor path after separating presentation from event polling and routing texture previews through `GuiBackend`. Milestones 12–14 were still open at that point.

The reusable `VulkanWindow` now owns GLFW initialization, a verified `GLFW_NO_API` window, resize callbacks, event polling, and cleanup; the probe uses it. After adding explicit `GraphicsCapabilities` and gating unsupported editor controls, `./gradlew build` passed and the OpenGL editor smoke check again passed create/import, undo/redo, save, Play/Pause/Step/Stop, viewport selection, 60 frames, and shutdown. The installed Vulkan probe still passed 180 frames across the initial, resized, and restore passes with zero validation errors. After shared-scene material tint and per-mesh PNG descriptors were added, `spirv-val` passed both modified scene shaders and `./gradlew build` passed again.

October 14 probe follow-up: the Vulkan ImGui renderer registers a sampled PNG thumbnail alongside the offscreen scene image, checks draw-data texture IDs against live registrations, and retires the descriptor after GPU work completes. Its dynamic host draw buffer releases partial allocations on failure. `VulkanClearFrames` waits for a nonzero framebuffer before acquiring during minimization. The probe presented three 60-frame passes; the compositor again returned `GLFW_ICONIFIED=false`, so actual minimization remains unverified.

October 19 editor integration: `./gradlew build --offline --no-daemon` and the OpenGL `--editor-smoke-test --window=1280x720` passed. With `VK_LAYER_KHRONOS_validation` enabled through a temporary local manifest, the Vulkan `--editor-smoke-test --vulkan-resize-smoke --window=1280x720` passed creation, duplicate/delete, import, undo/redo, save roundtrip, Play/Pause/Step/Stop, viewport selection, 60 rendered frames, and clean shutdown. The window resized to 1024×576 and back to 1280×720, recreating swapchain resources each time. No validation errors were reported. A separate `--vulkan --smoke-test --project=samples/linked-rooms --window=1280x720` rendered 25 scene meshes and completed 60 frames. The [full Vulkan editor capture](vulkan-editor-linked-rooms.png) was visually inspected at 1280×720: hierarchy, viewport, Inspector, and Assets panels fill the window, and the textured scene is upright. An initial capture exposed a render-area bug that clipped ImGui at the offscreen viewport dimensions; resetting the swapchain render area fixed it. The capture uses the presented swapchain image. An installed distribution copied to `/tmp` also rendered the linked-rooms project for 60 frames with validation enabled, confirming classpath shader and native-library loading outside the checkout. The scripted editor check does not exercise a hands-on gizmo drag, thumbnail selection/reimport, or actual window minimization. Standalone Vulkan game/export coverage and feature parity belong to milestone 14.

October 19 default selection: `./gradlew build --offline --no-daemon` passed after making Vulkan the editor default. `--editor-smoke-test --window=1280x720` selected Vulkan and passed all scripted editor assertions and 60 frames. `--legacy --editor-smoke-test --window=1280x720` selected OpenGL and passed the same checks. `--game --smoke-test --window=1280x720` selected OpenGL and completed 60 frames. Validation was unavailable for the default-selection run; the earlier validation-enabled Vulkan editor run above covers the same renderer path.
November 13 review fixes: `./gradlew test` passed, including new `VulkanDeferredReleasesTest` and `VulkanFormatsTest`. The Khronos validation layer was enabled through a temporary local manifest. With it, the default Vulkan `--editor-smoke-test --vulkan-resize-smoke --window=1280x720` passed all scripted editor assertions, recreated the swapchain at 1024×576 and 1280×720, rendered 60 frames, and reported no validation messages. With synchronization validation also enabled, the linked-rooms `--smoke-test` with two frames in flight rendered 25 meshes for 60 frames and reported no messages. `--vulkan-probe` passed three 60-frame passes. With the Vulkan driver hidden (`VK_DRIVER_FILES` pointing at a missing file), the default launch fell back to OpenGL and completed 60 frames; explicit `--vulkan` failed with the startup error. The [updated linked-rooms capture](vulkan-editor-linked-rooms.png) shows editor chrome colours matching the OpenGL editor; the previous capture was washed out because ImGui's sRGB colours were encoded twice. macOS/MoltenVK portability enumeration, the UNORM swapchain fallback, 64+ scene textures, and browsing 128+ asset previews were not exercised on hardware.

Feature matrix as of November 13, 2026 (milestone 14):

| Feature | OpenGL | Vulkan |
| --- | --- | --- |
| Window, device discovery, swapchain, resize | Supported | Supported; resize and recreation soak-tested on Linux |
| Textured meshes, depth, camera | Supported | Supported |
| Materials (tint, texture, specular, shininess) | Supported | Supported, same shader model |
| Directional and point lights (up to 8) | Supported | Supported via shared `SceneLighting` |
| Directional shadows (resolution, bias, coverage, 3×3 PCF) | Supported | Supported |
| Skybox | Supported | Supported; filters in linear space |
| Mipmaps | Supported; built on the CPU | Supported; GPU blits, CPU for textures with transparency |
| MSAA 2x and 4x | Supported; selection outline stays aliased | Supported, outline included |
| Alpha mask (with cut-out shadows) and blend | Supported | Supported |
| Selection outline | Supported | Supported (stencil silhouette, same offsets and colour) |
| Grid, collider, raycast, light overlays and gizmos | Supported (ImGui) | Supported (ImGui); hands-on gizmo drag waived |
| Frustum culling | Supported | Supported |
| Gameplay HUD | Supported | Supported in editor Play and standalone game |
| Standalone game | Opt-in with `--legacy` | Default |
| PNG screenshots | Supported | Full window when swapchain transfer reads are available; offscreen scene fallback |
| Diagnostics: draws, triangles, culled, CPU/GPU time | Supported | Supported; GPU time from timestamp queries |
| Scene shader reload with error recovery | Supported (`vertex.vert`, `fragment.frag`) | Supported (`vulkan/scene.vert`, `vulkan/scene.frag`, compiled by shaderc) |
| Installed editor/game, exported linked-rooms project | Supported | Supported |

Remaining differences: Vulkan is opt-in for the standalone game; ImGui translucency and text antialiasing blend in a different colour space; rounding differs at the 8-bit level; macOS and Windows Vulkan runs are unverified.


## System-of-systems refactor (November 2026)

The engine was split into systems with explicit ports and then into Gradle modules (see [Architecture](ARCHITECTURE.md)). Checks on Linux (Wayland, AMD Radeon RX 9070 XT, Vulkan default, OpenGL with `--legacy`):

- `./gradlew build` passes with 131 tests, including `ArchitectureTest` (layering rules with no known violations) and the new kernel, port-fake, control-system, and overlap/sound-event tests. The existing physics, character-controller, linked-rooms, gameplay, prefab, and persistence tests pass unchanged apart from driving the scene through `Simulation`.
- `--smoke-test`, `--editor-smoke-test`, `--smoke-test --game`, `--gameplay-smoke-test --legacy`, and `--vulkan-probe` pass. The installed distribution (`installDist`) ran `--game --smoke-test` from `/tmp`.
- Against the commit before the refactor, on the same machine, the Vulkan editor smoke run measured the same frame interval (50.5 ms in this window setup) and CPU frame work (0.58 ms versus 0.56 ms), and `--physics-benchmark` measured the same scene step with 20 moving bodies (30.0 ms versus 30.6 ms), isColliding (0.0155 versus 0.0157 ms), and raycast (0.161 versus 0.168 ms).
- Scene format unchanged: `--export-project` of `samples/linked-rooms` works, behaviors are registered by `main` before any mode runs (tests register them through a JUnit extension, so each test class passes when run alone), and encoding `samples/linked-rooms/scenes/main.scene.json` produces the same 73,670 bytes before and after the refactor.
- Unverified: hands-on play of `samples/linked-rooms` and audible sound cues after the audio and event rewiring, and builds on macOS and Windows.


## Milestone 17: glTF scene import (November 24, 2026)

Linux, same machine as the system-of-systems checks. `./gradlew build --offline` passes. The new `GltfImportTest` (hand-built `.gltf`, `.glb` and external `.bin`/PNG fixtures, `GltfFixtures`) covers:
- node hierarchy and transforms, including a compound rotation and a mirrored node compared by world matrix;
- scale and up-axis settings, and the linear-to-sRGB conversion of the base color factor (the shaders linearize tint);
- the embedded GLB texture, extracted and cataloged;
- missing `.bin` or image, and an unreadable model, with import rollback;
- collider opt-out per node and globally;
- unused normal, emissive and metallic-roughness maps reported through `Project.importModelReport` and `AssetManager.reimport`;
- export carrying buffers and images, and validation failing when one disappears;
- relocation of the project followed by reopening;
- reimport accepting added nodes and rejecting removed or renamed ones;
- failed reimport keeping the working asset;
- `AssetWatcher` change detection;
- `AssetReimporter` updating a linked instance (moved node, added node) while an instance override survives.

OBJ tests are unchanged and pass. `--smoke-test` rendered 60 frames under Vulkan and shut down cleanly (frame interval 6.06 ms mean, CPU frame work 0.56 ms).

Not verified:
- the import form (scale, up axis, collider list) and the "Auto reimport changed files" toggle in a desktop session;
- real exporter output (Blender, glTF-Transform) beyond the fixtures. KHR extensions, cameras, lights and skins are ignored;
- the watcher observes the project copy of a model, not the original import location. Re-exporting from an authoring tool to its original folder requires re-importing or copying over the project file.

## Milestone 18: animation

Automated: the full `./gradlew test --continue` suite passes, including `ClipSamplerTest` (linear/step, quaternion to Euler, wrapping, events), `ClipEditingTest` (record, delete, interpolation, scene round trip and validation), `AnimatorTest` (playback, speed, events across loops, name-path targets, Play/Stop and restart reset, an animated platform carrying a crate at 30, 60 and 144 Hz), `GltfAnimationTest` (`.gltf` and `.glb` clips, step interpolation, targets relative to the root), the animated prefab case in `GltfImportTest`, and the editor tests for undoable key recording and preview isolation. The existing door/plate, checkpoint and linked-rooms tests pass unchanged against the synthesized clips.

Smoke runs on the Linux desktop (RADV, radeonsi) passed: `--game --smoke-test --gameplay-smoke-test` under Vulkan and under `--legacy` OpenGL, and `--editor-smoke-test` under Vulkan, each rendering 60 frames and shutting down cleanly. Khronos validation was not enabled for these runs.

Not verified: hands-on use of the timeline (scrubbing, recording keys, hold preview) in a desktop session; imported clips from a real exporter (Blender, glTF-Transform) beyond the fixtures; macOS and Windows.


## Milestone 19: the puzzle game (November 24, 2026)

Linux only (Wayland, AMD Radeon RX 9070 XT, RADV/radeonsi). Khronos validation was not available for these runs.

**Automated.** `RoomsPlaythroughTest` covers the three new rooms with the player and crate physics: a crate thrown over the fence opens the gate (at 30, 60 and 144 Hz), the closed fence blocks the player, the ledge cannot be reached without crates and can with a two-crate stack, the ramp reaches the deck, the platform carries the player to the exit deck, and objectives advance through the checkpoints and survive a restart. `GameFlowTest` covers the title, pause and completion transitions. Scene-file tests cover fog and objective-checkpoint validation; `VulkanFrameUniformsTest` pins the std140 layout with the fog block.

**Soak.** `--smoke-test --soak-test --vulkan-resize-smoke --frame-samples=20000` on `samples/linked-rooms` (now 168 draws, five rooms) completed 20,010 frames under Vulkan with 42 Play, 42 Stop, 41 shader reloads and 41 model reimports; RSS 658 MiB, heap 161 MiB. The frame-time maximum (225 ms) and p95 (11.9 ms) come from the forced swapchain resizes, not from steady rendering; CPU frame mean was 0.76 ms.

**Feature matrix additions.**

| Feature | OpenGL | Vulkan |
| --- | --- | --- |
| Normal maps (glTF `normalTexture`, derivative tangent frame) | Supported | Supported (UNORM image, descriptor set 2) |
| Distance fog (scene settings) | Supported | Supported (scene meshes; skybox unfogged) |

**Screenshots** (1280×720, reviewed): [Vulkan room 3](screenshots/milestone-19/vulkan-room-3-fence.png) and [OpenGL room 3](screenshots/milestone-19/opengl-room-3-fence.png) show the brick wall and plank crate normal maps with matching lighting; [Vulkan room 5](screenshots/milestone-19/vulkan-room-5-ramp.png); [Vulkan fog](screenshots/milestone-19/vulkan-fog.png) and [OpenGL fog](screenshots/milestone-19/opengl-fog.png) are visually identical. The checked-in scene enables fog; the sky is the dark clear colour, so the default fog colour matches it.

**Not done.** Windows and macOS (MoltenVK) runs on hardware, running exported archives on those platforms, and the playtest by someone other than the author were not performed. CI only builds and tests on all three systems and publishes nothing. Hands-on play of the title, pause and completion screens, and audible output, are unverified. The exported-project launch for the larger sample was not rerun from `/tmp`.

## Milestone 21: audio (December 22, 2026)

Linux only (Wayland, PipeWire).

**Automated.** `SoundDecoderTest` covers WAV, Ogg Vorbis, the stereo downmix and damaged or four-channel files. `OpenAlAudioOutputTest` runs the adapter against OpenAL Soft's silent `null` backend: looping, stopping, unloadable files, clearing of errors, running out of sources, freeing of buffers, the state after a lost device, and volume scaling. `SceneAudioTest` covers the listener, moving sources, range, waiting for a voice, pause, level-complete and restart rules with `FakeAudioOutput`. `ProjectAudioTest` covers import, export of music and source sounds, and validation failures. `SoundSummaryTest` covers the Assets panel inspecting a sound only when its file changes. The existing suite and `ktlintCheck` pass.

**Smoke.** Under Vulkan and `--legacy`: `--smoke-test --gameplay-smoke-test --game`, `--editor-smoke-test` and `--smoke-test` on the bundled scene, and `--smoke-test --game` on an export of `samples/linked-rooms`. OpenAL Soft's log showed a device on the sound card with the PipeWire backend.

**Not done.** Nothing was checked by ear: music, attenuation, panning and the exit hum are unconfirmed. The editor's sound import, preview and pickers were not used by hand. No real device was unplugged; the tests trigger the disconnect directly. Windows and macOS were not run.

## Milestone 22: settings, gamepad and packaging (December 28, 2026)

Linux, AMD Radeon RX 9070 XT, Wayland.

- `./gradlew test ktlintCheck` passes, including tests for setting precedence and persistence, damaged and unwritable settings files, key capture and conflicts, the walk limit, stick dead zones, camera turning, the settings screen flow and the Vulkan present mode choice. The playthrough tests pass with the walk limit.
- `./gradlew packageApp` builds a 192 MB app image. Copied out of the checkout and started with an empty `PATH` and no `JAVA_HOME`, it passed `--smoke-test` under Vulkan, with `--legacy --fullscreen`, and with `--fullscreen --vsync`.
- From the installed distribution, the gameplay and editor smoke runs and sample-project runs with `--vsync` and `--fullscreen` passed under both backends. On Vulkan, V-sync raised the mean frame interval from about 1.2 ms to 4.2 ms.
- A screenshot of the settings screen was inspected.
- Code review found that the smoke runs never open a menu, and that the packaged game crashed on the title screen within seconds: imgui-java 1.90.0 frees JVM memory in its gamepad polling. After the workaround, the packaged game stayed on the title screen for 45 seconds under both backends. `MenuNavigationTest` drives the menus with a fake gamepad through ImGui: A on a fresh menu, A held while a menu opens, and the platform backend never seeing the gamepad flag.

Not verified: a physical gamepad (gameplay and menu navigation), clicking through the settings menu and key capture, switching fullscreen at runtime, settings surviving a restart by hand, and the Windows and macOS packages. No Vulkan validation layer was available.
