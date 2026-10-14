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
