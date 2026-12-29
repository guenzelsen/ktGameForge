# Game engine roadmap

The first playable milestone is complete: a pressure-plate level can be built in the editor, saved, reopened, played, and restarted without editing Kotlin code.

Updated December 29, 2026. All milestones 1–18 are complete. On November 18 the code was rebuilt as a multi-module system of systems (scheduler phases, ports and adapters, compiler-enforced layering); see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Both graphics backends support the linked-rooms feature set, and Vulkan runs the editor and standalone game by default, with OpenGL only via `--legacy`. Linux verification, the OpenGL/Vulkan comparison, and the feature matrix are recorded in [docs/VERIFICATION.md](docs/VERIFICATION.md). The user waived the hands-on checks of milestones 10 and 14 (editor gestures, gizmo drag, thumbnail clicks, minimization, audible output); they remain unverified, as do macOS and Windows desktop runs.

## Next cycle

The current cycle is [milestones 20–23](#cycle-after-milestone-19-player-ready-features). Milestones 20–23 are implemented except for their hands-on checks, so no planned implementation work remains. Milestone 19 stays open.

Milestones 15–18 are complete; 19 is implemented except its two hands-on items (planned November 15, 2026). They grow the linked-rooms sample into a short physics puzzle game. Players throw and stack crates, climb ramps and steps, and ride animated doors and platforms. The rooms use imported glTF props. Each milestone serves that game, and the final milestone ships it.

**Before milestone 15:** investigate the host faults recorded in the verification notes (zram oops, JDK SIGSEGVs, Btrfs checksum errors). Do this before using this Linux machine to record new baselines. Run a memory test and a filesystem scrub. Record the outcome in `docs/VERIFICATION.md`, then rerun the milestone 14 smoke and soak checks as the baseline for this cycle.

## GUI and graphics direction

The engine already renders the scene inside the editor: `EditorViewport` draws into an offscreen `ViewportSurface`, then `GuiBackend.image` displays it in a docked ImGui panel. OpenGL game mode renders directly to the window; Vulkan game mode draws a window-sized scene image behind the HUD. A new embedded scene viewport is therefore unnecessary; the immediate work is layout, typography, spacing, and interaction design.

The editor widgets use ImGui independently of the renderer. `Main` selects a GLFW platform backend with the local Vulkan draw-data renderer by default. `--legacy` selects `OpenGlImGuiBackend` and OpenGL graphics. See the [upstream backend guide](https://github.com/ocornut/imgui/blob/master/docs/BACKENDS.md).

Keep ImGui for this cycle and build a deliberate editor design on top of it. A replacement desktop toolkit would require evaluating docking, gizmos, focus/input, packaging, and GPU image sharing; revisit that choice if the redesigned workspace still fails its usability checks. Changing graphics APIs alone will not improve the appearance.

Use one selected graphics API for both scene and ImGui rendering in each process. Vulkan mode renders the scene into a Vulkan image sampled by the Vulkan GUI renderer; in game mode that image fills the window behind the HUD. Avoid making OpenGL/Vulkan image sharing or CPU readback a dependency of ordinary viewport display. Vulkan is the default for both the editor and the standalone game by user choice; OpenGL remains available with `--legacy`.

The ports now separate event polling from presentation and route viewport and texture previews through `GuiBackend`. The Vulkan adapter owns frame synchronization, image descriptors, and retirement; `ViewportSurface` remains an OpenGL style interface whose Vulkan implementation carries pixel dimensions. The project pins imgui-java 1.90.0 and uses its GLFW platform adapter with a local Vulkan renderer. The [imgui-java documentation](https://github.com/SpaiR/imgui-java) describes its GLFW/OpenGL integration and custom backend route.

## Current foundation

- OpenGL rendering with textured meshes, basic ambient/diffuse/specular lighting, and a skybox.
- Assimp model loading, including mesh geometry and diffuse material colors.
- Scene objects with IDs, parent/child relationships, and local/world transforms.
- AABB collisions, gravity, raycasts, walking, jumping, and object pickup/throwing.
- Component-based gameplay, versioned scene persistence, and linked or independent prefab instances.
- Docked ImGui editor with asset browsing, component/material inspection, gizmos, undo/redo, and isolated Play mode.
- Editable lights, directional shadows, shader reload, rendering diagnostics, and packaged game mode.
- OpenGL and Vulkan backends with the same scene feature set, shared light selection, and GPU timing.

Current limits: snapshot undo remains in use because measured edit latency is low; hands-on input and audible output remain unverified.

The Gradle entry point and LWJGL native selection cover Linux, macOS, and Windows. The corresponding notes in `AGENTS.md` have been updated. Linux startup and shutdown passed.

## 1. Stabilize the foundation

Make the existing demo a dependable base for new features.

- [x] Fix resource ownership and shutdown: release GPU and ImGui resources before destroying the window/context, remove duplicate cactus cleanup, and release the skybox texture, renderer cube mesh, and imported Assimp scene.
- [x] Introduce a fixed physics timestep with a bounded catch-up loop, and move both object and player simulation onto it. Make drag and friction independent of render frame rate.
- [x] Compute world AABBs from transformed mesh bounds, including rotation and parent transforms. Separate object collider offsets from the player's camera-relative collider assumptions.
- [x] Cover raycasts parallel to box faces and rays starting inside a box with focused tests.
- [x] Fix hierarchy selection clearing on object clicks and route keyboard/mouse input consistently between the editor and gameplay.
- [x] Add a test dependency and tests for transforms, bounds, and collision edge cases; run them in a build workflow.
- [x] Document setup and controls, update stale repository notes, and check launch/shutdown on Linux.

Progress: setup and controls are documented, and repository notes are updated. `./gradlew build --offline --no-daemon` passes. The Linux desktop smoke test (`./gradlew run --args=--smoke-test --offline --no-daemon`) rendered 60 frames and shut down cleanly on three consecutive runs. A three-platform build workflow is configured.

**Done when:** the demo launches and closes cleanly, selection stays selected, rotated bounds match the scene, and physics behaves consistently at different render frame rates.

## 2. Save and load scenes

Make editor changes persistent. Before this milestone, the demo scene was constructed in `Main.kt`.

- [x] Define a versioned scene format with stable object IDs, names, hierarchy, transforms, model/material references, gravity settings, and skybox references.
- [x] Give assets stable paths or IDs and a central loader/cache with explicit ownership. Store asset references in scene files rather than GPU handles.
- [x] Support built-in geometry, such as the floor, in the scene format.
- [x] Add New, Open, Save, and Save As actions, an unsaved-changes indicator, and useful load errors.
- [x] Move the sample scene into a scene file and resolve assets independently of the repository's working directory.
- [x] Test save/load round trips, missing assets, and unsupported file versions.

Progress: version 1 scene files preserve object IDs, hierarchy, transforms, model mesh and texture references, gravity, built-in floors, and skybox faces. The editor has file actions and marks inspector changes as unsaved. `./gradlew build --offline --no-daemon` passes, and the installed Linux application rendered 60 frames from `/tmp` with both the bundled scene and an external scene file, then shut down cleanly. Interactive file actions have not yet had a manual UI check.

**Done when:** an edited scene can be reopened after restarting, with its hierarchy, transforms, and asset assignments preserved.

## 3. Turn the inspector into a level editor

Let users build a level directly in the application.

- [x] Add create, rename, duplicate, delete, and reparent actions, with protection against hierarchy cycles.
- [x] Add an asset browser and insert imported models into the scene.
- [x] Render the scene into a docked viewport and add an independent editor camera.
- [x] Add viewport selection, a selection outline, and move/rotate/scale gizmos with snapping and local/world modes.
- [x] Add undo/redo for object creation, deletion, reparenting, and property changes.
- [x] Add Play, Pause, Step, and Stop controls. Play uses a scene snapshot; Stop restores the editable scene.
- [x] Show a grid, collider bounds, raycasts, and light markers as optional editor overlays.

Progress: the editor now provides hierarchy actions, a bundled-model asset browser, a docked framebuffer viewport with an independent fly camera, bounds-based picking and a silhouette outline, ImGuizmo transform handles with snapping/local/world modes, snapshot undo/redo, isolated Play/Pause/Step/Stop, and optional overlays. `./gradlew build --offline --no-daemon` passes, including eight focused editor regression tests. The Linux editor integration smoke check passed all editing/history/save/playback assertions, rendered 60 frames without OpenGL errors, and shut down cleanly. Its screenshot was visually inspected. Full hands-on mouse/keyboard interaction coverage remains unverified. The asset browser uses bundled OBJ resources; arbitrary external asset import is not included.

**Done when:** a user can assemble a room, place props, undo a mistake, save it, and test it without changing source code.

## 4. Add reusable gameplay behavior

Use a small interaction demo to guide the engine's architecture.

- [x] Introduce a lightweight component API for mesh renderers, colliders, rigid bodies, lights, and Kotlin behaviors, with clear creation/update/destruction hooks.
- [x] Extend scene serialization and the inspector to support components.
- [x] Separate static bodies, dynamic bodies, and trigger volumes; add collision layers and enter/exit events.
- [x] Add configurable input actions, interaction distance limits, and explicit interaction eligibility.
- [x] Add reusable object templates (prefabs), beginning with instantiate-and-save support.
- [x] Add audio playback and a minimal gameplay HUD.
- [x] Build a sample: pick up a crate, place it on a pressure plate, open a door, and reach an exit.

Progress: version 2 scenes serialize mesh renderer, collider, rigid body, light, interaction, and registered Kotlin behavior components. The inspector supports their configuration; prefab instances and duplicates remap internal IDs. Static/dynamic/trigger bodies, collision masks and enter/exit events, configurable input actions and pickup distance, WAV effects, a gameplay HUD, and the crate/plate/door/exit sample are implemented. The packaged gameplay integration check completed the puzzle through the shared interaction/simulation APIs and verified Play/Stop restart. Review fixes include held-crate trigger activation, multiple plates controlling a door, lifecycle cleanup, prefab links, and version 1 hierarchy migration. Audible output and complete hands-on interaction coverage remain unverified.

**Done when:** several objects can share behaviors, and the sample level can be completed and restarted through Play/Stop.

## 5. Improve materials and lighting

Make scene appearance configurable through the editor.

- [x] Introduce editable materials with texture, tint, and specular settings, including imported material textures.
- [x] Add scene light objects with color, intensity, and range; support directional and point lights.
- [x] Add directional shadow mapping with editor controls for shadow quality and bias.
- [x] Establish consistent color handling and add tone mapping if an HDR render target is introduced.
- [x] Add shader reload with visible compile errors and keep the last working shader on failure.

Progress: the inspector edits texture/tint/specular materials and directional/point lights; imported OBJ diffuse texture references survive scene saves. The first directional light casts filtered shadows with saved quality/bias/coverage settings. Texture, tint and light inputs use sRGB with linear lighting and one output encoding; the target remains LDR, so HDR tone mapping is not required. Surface shader reload reports compile/link/uniform errors and retains the last working program. Linux desktop checks verified textured rendering, shadows, failed reload recovery, and clean shutdown; screenshots were inspected. Review fixes include inverse-transpose normals, shadow framebuffer restoration, singular transforms, and cleanup of failed shader allocations.

**Done when:** a saved scene preserves material/light edits and shows textured objects casting stable shadows.

## 6. Measure performance and ship a demo

- [x] Add frame-time, draw-call, triangle-count, and physics-time diagnostics.
- [x] Add frustum culling, then consider instancing repeated meshes if measurements show draw-call overhead.
- [x] Add a collision broad phase when object counts make pair checks a measured bottleneck.
- [x] Build distributions with assets included and test launch outside the source checkout.
- [x] Add a startup scene setting and a game mode that launches without editor panels.

Progress: frame/physics timings, submitted draw/triangle counts and culled-object counts are visible in the viewport. Frustum culling and measured sweep-and-prune overlap detection are implemented. The 1,000-collider benchmark reduced candidate checks from 499,500 to 4,500; the demo's 21 submissions do not justify instancing. ZIP/TAR distributions include assets and documentation; the installed Linux game and editor both passed from `/tmp`. Startup configuration, external overrides, and `--game` launch without editor panels are supported. Build and 31 regression tests pass. Platform/methodology details and performance baselines are documented in [docs/VERIFICATION.md](docs/VERIFICATION.md).

**Done when:** another person can launch the packaged demo, play the sample level, and exit cleanly; performance is measured against a documented scene and target machine.

## 7. Project folders and external assets

Let the installed editor work with assets outside the engine repository.

- [x] Add New/Open Project with a project document, asset directory, scene directory, and startup scene. Keep bundled samples available and preserve existing scene loading.
- [x] Introduce asset IDs and a project catalog mapping them to portable relative paths and import settings. Define migration for existing path references; moving the project or renaming an asset through the editor must preserve references.
- [x] Import OBJ models with their MTL files and supported diffuse textures into the project, with clear dependency errors and filename conflict handling. Preserve source files and record import settings.
- [x] Replace the static Assets list with project folders, search, type filters, and model/texture previews. Support inserting models and assigning textures from this browser.
- [x] Add explicit Reimport with visible errors. Prepare replacements before swapping live resources; keep the previous working asset if import fails, and release replaced resources only when no live scene uses them.
- [x] Test missing dependencies, conflicting filenames, renamed assets, failed reimport, legacy scenes, and reopening a relocated project.

**Supporting refactoring:** `AssetManager` currently combines classpath extraction, model loading, GPU upload, and caching. Separate asset lookup and CPU import from GPU resource ownership, using the existing `GraphicsResourceFactory` boundary. Keep GPU creation/replacement on the graphics thread. Define how mesh references survive reimport; report removed or ambiguous meshes instead of silently assigning a different mesh index.

**Done when:** import a textured OBJ into an installed editor, save a scene, close the application, move the project folder, and reopen it with the same geometry and materials without rebuilding Kotlin code.

Progress: project catalogs store UUID references and relative files; existing bundled paths still load. OBJ, MTL, and diffuse texture imports, searchable asset folders and previews, texture assignment, and explicit reimport are implemented. The build and regression suite pass. A packaged Linux launcher rendered a project scene containing a textured OBJ from `/tmp` and rendered it again after the project folder was copied to a different location; both 60-frame runs shut down cleanly. Automated tests cover dependency errors, duplicate source names, ID-preserving rename, failed reimport, legacy scenes, and relocation. Hands-on clicking through every new editor control remains unverified.

## 8. Faster and safer level editing

Make arranging a room comfortable once projects contain more than a few objects.

- [x] Add hierarchy search, focus selected object, and shortcuts for save, undo/redo, duplicate, and delete, respecting text fields and viewport input capture.
- [x] Add multi-selection with grouped move/rotate/scale, duplicate, and delete. Define active-object and shared-pivot behavior; each gesture should remain one undo entry.
- [x] Add hierarchy drag-and-drop and a preserve-world-transform reparent option. Reject cycles and explain transforms that cannot be represented without shear.
- [x] Persist editor layout, camera, and recent projects separately from scene content.
- [x] Add atomic scene/project saves, recovery snapshots, and an unsaved-work prompt on closing or switching projects. Offer recovery explicitly without overwriting the last saved scene.
- [x] Measure editor latency and history memory on a documented larger scene. Keep snapshot undo unless measurements justify a change; introduce edit commands only for operations that need them.

**Supporting refactoring:** separate project/file actions and hierarchy/asset panels from `EditorUi` as these workflows grow. Give completed edit gestures an explicit commit/revision boundary so dirty-state checks do not need to capture the whole scene every frame. Keep save, undo/redo, continuous drags, and Play/Stop semantics covered by regression tests.

Progress: hierarchy search, focus, shortcuts, group transforms, grouped duplicate/delete, drag-and-drop reparenting, user layout/camera/recent-project state, atomic documents, recovery sidecars, and unsaved-work prompts are implemented. A 520-object benchmark measured 0.151 ms per committed edit and about 26.54 MiB for 60 retained snapshots, so snapshot history remains. Build, regression tests, and Linux editor smoke passed. Hands-on verification of every new mouse/keyboard gesture remains pending.

**Done when:** build a room from imported props, arrange and duplicate a group, undo the operation, reparent without an unexpected jump, recover unsaved work after interruption, and reopen the preferred editor layout.

## 9. Linked prefabs and instance overrides

Make repeated room sections and puzzles maintainable as their design changes.

- [x] Preserve prefab asset identity and stable IDs for objects within the prefab when instantiating it. Keep independent-copy instantiation available.
- [x] Track instance property overrides and show them in the inspector. Support revert, explicit apply-to-prefab, and unpack actions with undo.
- [x] Propagate prefab changes to instances while preserving overrides. Define behavior for deleted source objects, added/removed components, missing prefab assets, and conflicting edits.
- [x] Remap internal object references per instance and validate external references. Show missing targets through object pickers and scene diagnostics.
- [x] Version prefab/scene data and migrate existing independent copies without inventing a source link. Start with one level of prefab instances; nested prefabs follow only when needed.
- [x] Test propagation, apply/revert, undo, save/reopen, and Play/Stop with two instances whose internal door/plate links must remain separate.

**Supporting refactoring:** `ComponentFile` currently puts all component settings in one record, and duplication/prefabs each remap `target` themselves. Introduce component-specific serialization/validation and shared reference traversal before adding override paths. Specify stable property identifiers and migration rules so later component changes cannot silently invalidate saved overrides.

**Depends on:** project asset identity from milestone 7 and edit transaction handling from milestone 8.

Progress: version 3 scenes serialize component-specific settings and retain prefab asset references, source node IDs, and a source baseline; existing version 1–2 copies remain independent. The editor can insert linked or independent copies, list overrides, revert, apply, refresh, and unpack. Source changes merge property by property across instances; instance values win conflicts. Missing source files and missing object targets are visible diagnostics. Regression tests cover two isolated door/plate instances, material override propagation, source structure changes, undo, and Play/Stop. Build and Linux editor smoke verification are recorded in `docs/VERIFICATION.md`. Hands-on mouse interaction remains pending.

**Done when:** place two instances of a room prefab, override a material in one, change the source room, and verify both instances update while the material override and independent gameplay links survive save/reopen.

## 10. Build and share a larger sample

Use a level with several connected rooms to prove the new authoring workflow.

- [x] Move pressure-plate/door coordination and puzzle status out of generic `Scene` simulation into a sample gameplay coordinator or behaviors. Preserve the existing demo, including multiple plates controlling one door.
- [x] Add reusable interaction prompts and configurable objectives so the HUD can describe the authored level and current input bindings.
- [x] Author several rooms using imported assets and linked puzzle prefabs; include a checkpoint/restart flow with clearly defined reset behavior.
- [x] Add project validation for missing assets and broken object references, followed by export of the startup scene, required assets/prefabs, and launch configuration for the existing game distribution.
- [x] Verify the exported project launches outside the checkout and source project directory. Record editor responsiveness and rendering/physics measurements.
- [x] Manually check import, editing, prefabs, Play/Stop, editor input, and audible output in the exported project. *Waived by the user on November 13, 2026; these hands-on checks remain unverified.*

Progress: two linked puzzle rooms, an imported textured OBJ panel, ordered objectives, and a checkpoint are included in `samples/linked-rooms` and the distributions. Project export copies the startup scene and reachable assets after validating references and dependencies. An automated playthrough completes both rooms and restarts from the checkpoint; the installed Linux game and editor each rendered 60 frames from the exported project outside the checkout. The final 62-test suite, full build and distributions, editor benchmark, rendering and physics measurements, and visual screenshot inspection are recorded in `docs/VERIFICATION.md`. Hands-on editor gestures and audible output were waived by the user and remain unverified.

**Done when:** another person can open the project in the installed editor or launch its exported game, complete the rooms, restart at the documented checkpoint, and exit cleanly without access to the author's source assets.

## 11. Redesign the editor workspace

Make the editor comfortable for sustained level editing before adding more controls.

- [x] Capture the existing linked-rooms workspace and define a reference layout: top menu and play toolbar, hierarchy on the left, scene viewport in the center, inspector on the right, and Assets/Console tabs below. Keep diagnostics and rendering settings in dedicated panels or popovers.
- [x] Define shared theme values for a restrained dark palette, readable contrast, spacing, control heights, selection/focus states, and aligned property labels. Bundle a licensed readable font and consistent icons with text/tooltips; replace the fixed global font scale with deliberate font sizes and DPI-aware sizing.
- [x] Move project/file/export actions out of the hierarchy into menus and dialogs. Put unsaved state and project/scene names in a consistent header; give success messages, warnings, and errors distinct presentation.
- [x] Simplify the viewport toolbar into play controls and compact transform tools; move overlay toggles and rendering options into menus. Preserve the current embedded viewport, camera controls, picking, and gizmos.
- [x] Group inspector properties into clear component sections with consistent field widths. Improve asset browsing with predictable thumbnails, readable names, selection states, and empty/error states.
- [x] Preserve saved docking layouts, provide Reset Layout, and handle narrow panels gracefully. Verify text and image sizing at 100%, 150%, and 200% display scaling, including accurate viewport picking after resize.
- [x] Capture before/after screenshots at 1280×720 and 1920×1080; manually exercise import, selection, property editing, undo, save/reopen, and Play/Stop. Check keyboard focus, mouse capture, and confirmation dialogs, then record results in `docs/VERIFICATION.md`.

**Done when:** the linked-rooms workflow is usable at both reference sizes without clipped primary controls, the scene is the main workspace, and file actions and common editing tools are easy to find. Review the actual screenshots before calling the redesign complete.

Completed October 12, 2026: the linked-rooms workspace has the reference dock layout, main menu and scene header, scaled Noto Sans theme, focused hierarchy, component inspector, grouped asset browser, typed Console notices, and compact viewport controls. Before/after screenshots at both reference sizes and 100%/150%/200% scale checks were reviewed. Build, regression tests, linked-rooms visual smoke, and editor interaction smoke passed; the user accepted the manual checks. See `docs/VERIFICATION.md` for the scope and limits of those checks.

## 12. Prove early Vulkan support

Build a narrow technical prototype immediately after the first editor design pass. This milestone does not promise scene-rendering parity.

Completed October 19, 2026: `--vulkan-probe` runs a textured, depth-tested mesh through an offscreen Vulkan image sampled in a dockable imgui-java panel. The installed Linux launcher presented three 60-frame passes around resize and attempted iconify/restore with zero Khronos validation errors. The compositor did not acknowledge iconification, so actual minimize behavior remains to verify on a supported desktop. Shader sources and packaged SPIR-V are reproducible through `scripts/compile-vulkan-shaders.sh`. The integrated editor now supplies a full ImGui capture, including the sampled viewport, for visual inspection.

Follow-up: the probe now exercises a second ImGui sampled-image registration for a PNG thumbnail and releases it before the image; acquisition waits for a drawable framebuffer during minimization. The new descriptor path passed a 180-frame desktop run without validation enabled. Real minimization, GUI visual inspection, and integration into `EngineApplication` remain open.

- [x] Add an explicit experimental Vulkan launch path and LWJGL Vulkan dependencies. Vulkan is now the editor default by user choice; report missing loader/device/features clearly and show how to launch OpenGL with `--legacy`. Record the minimum Vulkan version, required extensions, test GPU, and driver.
- [x] Create a GLFW window without an OpenGL context, instance, surface, device/queues, and swapchain. Establish validation output, frame synchronization, zero-size framebuffer handling, resize/restore behavior, and deterministic cleanup, including partial startup failures. Actual iconification remains unverified on this compositor.
- [x] Render a textured mesh with depth and a movable camera using a reproducible SPIR-V shader build. Package shader outputs so the installed prototype runs outside the checkout without requiring a shader compiler at runtime.
- [x] Prove Java ImGui integration with a local LWJGL draw-data renderer and imgui-java's GLFW platform adapter. Verify font upload, clipping, input callbacks, and a sampled offscreen image in a docked panel.
- [x] Document prototype limitations, implementation choice, validation output, screenshots, and startup/shutdown/resize results. Run on an available Vulkan desktop.

**Done when:** an installed opt-in prototype shows a textured mesh and an ImGui panel displaying a Vulkan image, survives resizing and minimization, and closes without validation errors. Resolve Java GUI integration feasibility before broad renderer work.

## 13. Integrate Vulkan with the existing editor

Use the prototype to refine the existing boundaries and connect the same editing workflow to both backends.

- [x] Select matching window, graphics/resource, and GUI adapters at startup. Separate event polling from rendering/presentation; define who acquires a frame, records work, submits it, and presents it.
- [x] Replace implicit framebuffer assumptions with explicit scene-target and frame operations. Define viewport dimensions in framebuffer pixels, image orientation, render-to-sample transitions, and resize behavior for both backends.
- [x] Route viewport images and asset thumbnails through a GUI image registration/display abstraction. Keep API handles inside adapters; retire descriptors when assets are reimported, viewports resize, or the editor closes.
- [x] Implement Vulkan mesh/texture uploads, depth-tested scene rendering, camera transforms, basic material tint/textures and directional lighting through the shared resource/rendering ports. Keep scene/project formats and editor session behavior independent of backend selection.
- [x] Retire GPU resources after submitted work finishes for scene replacement, reimport, Play/Stop, resizing, and shutdown; keep input callbacks and cursor capture intact.
- [x] Expose backend capabilities so unsupported shadows, outlines, shader reload, or diagnostics are clearly unavailable. Update `docs/ARCHITECTURE.md` with actual frame flow and resource ownership.
- [x] Run the regression suite and OpenGL smoke checks; add Vulkan desktop smoke coverage for scene display, resize, picking, save/reopen, and Play/Stop. Record screenshots and validation results. Hands-on gizmo and thumbnail interaction remain part of milestone 14 verification.

**Done when:** the same basic project opens and can be edited, saved, and played under either backend, with working viewport and asset images, no OpenGL context required by Vulkan mode, and explicit reporting of missing rendering features.

## 14. Verify Vulkan against the authored sample

Expand from a working editor viewport to a useful experimental backend.

- [x] Track a feature matrix for materials, directional/point lights, skybox, shadows, selection outlines, overlays, culling, HUD, screenshots, diagnostics, and shader reload. Implement the missing features needed by linked-rooms; document any remaining differences.
- [x] Verify editor and standalone game paths from installed distributions and exported projects outside the checkout. Complete both rooms, restart from the checkpoint, and exercise repeated Play/Stop and asset reload.
- [x] Compare screenshots and CPU/GPU timing on the same scene, camera, resolution, machine, and presentation settings. Record frame-time distributions and memory use; Vulkan support carries no assumed performance improvement.
- [x] Run validation and sustained resize/reload/shutdown checks on Linux.
- [x] Close the remaining milestone 10 hands-on and audible-output checks where possible. Publish the supported feature matrix and keep Vulkan opt-in until the required workflow passes. *The user waived the hands-on checks. Vulkan was later made the default for the standalone game as well.*

Completed November 13, 2026:
- **Shared lighting.** `graphics.SceneLighting` now provides light selection and shadow framing for both renderers.
- **Vulkan renderer.** It now has per-pixel Phong lighting with up to eight directional/point lights, directional shadows with 3×3 PCF, the skybox, and the stencil selection outline. It reloads the scene shaders at runtime through shaderc and records GPU timestamps.
- **Vulkan game mode.** `--game` runs the standalone game, drawing a window-sized scene target behind the HUD.
- **Measurement flags.** Smoke runs gained `--frame-samples`, percentile and memory reporting, `--vsync`, and `--soak-test`.
- **Validated runs.** The installed distribution and exported project in `/tmp` passed with Khronos validation: editor, game, gameplay, and resize smoke, the probe, and a 254-second soak. The soak covered 83 shader reloads, 83 model reimports, 84 Play/Stop cycles, and about 2,000 swapchain recreations. The game, gameplay, and editor/resize smoke runs also passed with synchronization validation.
- **OpenGL vs Vulkan.** Screenshots differ by 0.48–0.58/255 on average for game scenes. Frame intervals match at the display rate, and neither backend is meaningfully faster.
- **Not covered.** The full linked-rooms playthrough is covered by the backend-independent regression test rather than scripted window input. Hands-on checks were waived.

**Done when:** the exported sample can be completed under Vulkan on Linux, rendering differences are documented, and OpenGL still passes its existing regression and desktop checks.

## 15. Reliable puzzle physics

Make thrown and stacked crates behave predictably. Before this milestone the physics system (now `PhysicsWorld`) moved a box to its destination and rolls back the whole axis step on contact. Fast throws can tunnel through thin walls. Blocked objects stop up to one step short of a surface and can hover above floors. Movement checks and raycasts scan every scene object.

- [x] Reproduce the failures first. Add deterministic tests for fast throws against a thin wall, a crate dropped from height, a three-crate stack, and a crate resting on a pressure plate. Record the current failures before changing behavior.
- [x] Replace rollback with swept AABB movement. Move each axis to the time of impact, slide along the remaining motion, and report contact normals. Keep the fixed timestep and frame-rate-independent drag and friction.
- [x] Resolve dynamic-versus-dynamic contacts so crates can push each other and stack without jitter or sinking. Add sleeping for resting bodies.
- [x] Add a `kinematic` body type for scripted movers. It pushes and carries dynamic bodies, but it is not pushed back. Version the scene format and migrate existing files.
- [x] Route movement queries and raycasts through `BroadPhase` if the 1,000-collider benchmark shows the linear scan dominates. Record before/after numbers either way.
- [x] Decide whether incremental fixes are enough or whether a physics library is warranted. Record the measurements and the decision in `docs/ARCHITECTURE.md`.

Completed November 16, 2026: `PhysicsSystemTest` reproduced tunnelling, hovering and stack gaps before the change and now passes at 30, 60 and 144 Hz. Movement is swept per axis (`AABB.sweep`), crates push each other and sleep when resting, and `kinematic` bodies (scene version 4) carry and push dynamic bodies; `Door` in the samples is kinematic. A `SpatialIndex` grid cut a 20-body step over 1,020 colliders from 4.70 ms to 1.58 ms; raycasts stay linear at 0.17 ms. Incremental fixes were judged sufficient and the decision is recorded in `docs/ARCHITECTURE.md`. The player is still outside the physics system (milestone 16). Hands-on throwing and stacking in a desktop session remain unverified.

**Done when:** the reproduction tests pass at 30, 60, and 144 Hz render rates; a thrown crate never passes through a 0.1-unit wall; a three-crate stack settles within two seconds and stays still; and the linked-rooms playthrough test still passes.

## 16. Player character controller

Give the player movement that suits authored levels with ramps, steps, and moving floors. The current player is a camera-relative AABB without slope or step handling.

- [x] Introduce a capsule collider for the player. Add the capsule to the collider shapes, and keep box colliders for scene objects. *The player body is a capsule approximated by spheres. Scene objects keep box and ramp colliders.*
- [x] Add slope limits, step-up height, ground snapping on descents, and coyote time for jumps. Store these as tunable player settings in the scene.
- [x] Let the player stand on kinematic movers from milestone 15 and inherit their motion. Let the player push dynamic crates with a configurable force. *The force is `pushSpeed`, a speed given to the crate.*
- [x] Separate the controller from `PlayerController` input handling so the player can be driven by tests and replays as well as by input.
- [x] Show the capsule, ground normal, and step probes as editor overlays. Add an inspector section for player settings. *Settings are in the scene settings panel, not the component inspector.*
- [x] Add regression tests for walking up a ramp at the slope limit, failing above it, stepping onto a 0.3-unit ledge, riding a platform, and pushing a crate. *Ramp tests use 40 degrees (climbs) and 46 degrees (blocked) against the default 45-degree limit, at 30, 60, and 144 Hz.*

Also added: a wedge ramp collider and mesh, a `movingPlatform` behavior, and a movement course in the linked-rooms sample. The course has a ramp, three 0.3-unit steps, and a moving platform.

**Done when:** a test room with ramps, stairs, a ledge, and a moving platform can be traversed without snagging or jitter, at all three test frame rates, under both backends.

Completed November 16, 2026. `CharacterControllerTest` covers the ramp, step, ledge, platform, crate, and coyote cases at 30, 60, and 144 Hz, and `LinkedRoomsCourseTest` walks the sample's ramp, stairs, and platform. The physics is backend-independent, so the regression tests stand in for the backend check. Hands-on traversal in a desktop session under OpenGL and Vulkan has not been run and remains unverified.

**Decisions (November 16, 2026):**
- Ramps use a dedicated wedge/ramp collider shape in `Collider` config, not oriented boxes. Its player query is plane-based, and crates collide with it through the same plane contact. No scene format bump: the shape field is optional with a default, so existing version 4 files load unchanged.
- The test room is added to the linked-rooms sample, not created as a separate scene.
- Order per fixed step: kinematic pass, then character step, then dynamic pass. `PhysicsWorld` runs all three in the `PHYSICS` phase (originally `Scene.update`, before the November 18 rebuild).
- Overlays (body box, ground normal, step probe) draw through the existing `EditorViewport` window draw list.
- New `SceneSettings` fields need explicit validation in `SceneFiles`.

## 17. glTF scene import

Import authored props and room pieces with their hierarchy intact. `ModelLoader` currently reads the Assimp mesh array, ignores node transforms, and keeps only a diffuse color and texture per material.

- [x] Traverse the Assimp node tree. Apply node transforms, keep names, and map each node to a stable path so mesh references survive reimport. Existing OBJ references must keep working.
- [x] Import glTF 2.0 (`.gltf` and `.glb`), including embedded and external images. Map base color factor and texture into the existing material. Read normal, metallic-roughness, and emissive maps; store them for milestone 19 and report any that are not used yet.
- [x] Insert multi-node models as linked prefabs whose hierarchy mirrors the file. Generate box colliders from node bounds, with a per-node opt-out in import settings.
- [x] Extend the project catalog with glTF import settings (scale, up axis, collider generation). Extend dependency validation and export to cover `.bin` buffers and images.
- [x] Watch imported source files and offer automatic reimport through the existing failure-safe reimport path. Never replace a working asset with a failed import.
- [x] Test node transforms, renamed and removed nodes on reimport, missing buffers and images, `.glb` with embedded textures, and save/reopen after relocating the project.

**Done when:** a multi-part glTF room piece imports into a project with its hierarchy, transforms, and textures. It saves and reopens after the project is moved, and it updates in place when its source file changes.

Completed November 24, 2026 (automated checks only). `ModelLoader.loadScene` imports glTF/GLB node hierarchies with transforms, stable node paths, base color, and embedded or external images; OBJ imports are unchanged. Normal, metallic-roughness and emissive maps are stored and reported as unused. Importing a glTF writes a prefab source with one object per node and box colliders (with per-node and global opt-out), and "Insert model" instantiates it as a linked prefab. Scale, up axis, and collider settings are stored in the catalog. Validation and export cover `.bin` buffers and images. `AssetWatcher` plus the "Auto reimport changed files" toggle reimport edited project files through the failure-safe path. Reimport accepts added nodes and rejects removed or renamed ones. `GltfImportTest` covers the cases listed above, including relocation. The watcher polls the project copies of the files, not the original import source. Hands-on use of the import form and auto reimport in a desktop session is unverified.

## 18. Animation

Replace teleporting and step-wise doors with authored motion. Use the same animation data for imported and editor-authored movement.

- [x] Import glTF node animations (translation, rotation, scale) into a backend-independent animation clip format with linear and step interpolation.
- [x] Add an `Animator` component with clip playback, looping, speed, and events at named times. Drive it from behaviors such as `Door` and a new moving platform. Sample on the fixed physics step so kinematic movers stay in sync with collisions.
- [x] Add a minimal keyframe editor in the inspector: record the selected object's transform at a time and scrub a timeline. Recorded keys use the same clip format as imported animations.
- [x] Keep animation state out of saved scenes except authored clips and settings. Reset it on Play/Stop and checkpoint restart.
- [x] Defer skinned meshes unless the sample game needs an animated character. If it does, plan GPU skinning for both backends as a separate milestone.
- [x] Test clip sampling, events, Play/Stop reset, checkpoint reset, and a platform carrying a crate and the player.

**Done when:** doors and platforms in the sample animate smoothly from authored or imported clips, carry the player and crates without clipping, and reset correctly on restart under both backends.

Completed November 24, 2026 (automated checks only). The `animation` package defines `AnimationClip`, tracks, keyframes (linear or step), events, and `ClipSampler`. glTF/GLB node animations import into the prefab root's `Animator` (cubic spline is imported as linear with a warning; Assimp does not report step mode, so it is read from the glTF JSON). `AnimationSystem` advances animators in `PRE_PHYSICS`, ahead of the kinematic pass, so animated platforms carry crates and the player without the earlier one-step lag. `Door` and `MovingPlatform` use an authored `open`/`move` clip when present and otherwise synthesize one from `travel`, so existing scenes load unchanged without a version bump. The inspector has a minimal keyframe editor; scrubbing is a preview that is restored before any snapshot. Skinned meshes remain deferred because the sample needs no animated character. Animated rotation and scale are not carried by kinematic movers (translation only). The sample scenes still use the synthesized clips; no sample asset was authored with clips. Tests cover clip sampling, events, import, recording and undo, preview isolation, Play/Stop reset, and a platform carrying a crate at 30, 60 and 144 Hz. Hands-on timeline use and backend-specific visual checks of animated props are unverified; the game, gameplay and editor smoke runs passed under both backends.

## 19. Ship the puzzle game

Use milestones 15–18 in a finished, shareable game and set a visual target for it.

- [x] Author three or more rooms from imported glTF props. Include throwing across a gap, a crate stack to reach a ledge, a ramp, and a timed or moving platform. Keep the linked-rooms rooms as the opening.
- [x] Choose a visual target with reference screenshots. Implement only what it requires, likely normal maps from milestone 17 and distance fog, in both backends. Update the feature matrix in `docs/VERIFICATION.md`.
- [x] Add a title screen, pause menu with restart-from-checkpoint and quit, and a completion screen. Show controls from the current input bindings.
- [x] Extend the automated playthrough to the new rooms using the milestone 16 test driver, and rerun the soak test on the larger project.
- [ ] Run the exported game from release archives on Linux, Windows, and macOS (MoltenVK). Record which platforms were verified on hardware and which only in CI.
- [ ] Have someone other than the author play the exported game from start to finish. Record their issues and fix the blocking ones. This hands-on check is required for this milestone.

**Done when:** a player without the source checkout can download the release, launch it on at least two desktop platforms, finish every room, restart from checkpoints, and quit cleanly. Screenshots, measurements, and remaining limits are recorded.

Implemented November 24, 2026 (automated checks and Linux smoke runs only). Normal maps and distance fog render in both backends; `./gradlew generateSample` adds three glTF-prop rooms to `samples/linked-rooms` (throw over a fence, crate stack to a ledge, ramp and moving platform); objectives can be solved by checkpoints; the game has title, pause and completion screens; `RoomsPlaythroughTest` and a 20,000-frame soak cover the larger project. The two items above stay open on purpose: archives on Windows and macOS hardware, and a playtest by someone else, were not done, so the "Done when" condition is not met. See `docs/VERIFICATION.md`.

## Cycle after milestone 19: player-ready features

Planned December 22, 2026. Milestones run in this order: the settings menu (22) needs the audio volumes from 21, and the packaged runtime must include 21's native libraries. Not part of this cycle: the physics step slowdown (`--physics-benchmark` measured 32 ms with 20 moving bodies on December 22, against 1.58 ms recorded in milestone 15), a game-module entry point for code outside the engine, and milestone 19's two open checks.

Every milestone follows the same rules. The project is in development, so there is no backward compatibility: a format change converts the shipped files. New serialized fields come with codec, `ComponentProperties` and inspector support where they apply. It ends with automated tests, smoke runs under Vulkan and `--legacy`, an updated `docs/ARCHITECTURE.md` and README, and a passing `ktlintCheck`. Hands-on checks stay open until someone has done them.

## 20. Multiple levels and saved progress

A project has one `startupScene`, and checkpoint progress is lost on quit.

- [x] Add an ordered level list, a stable project ID and a title to `ProjectFile`; the title replaces the hardcoded "Linked Rooms" in `GameMenus`. The list and ID are required, and the ID is assigned when the project is created, never at load.
- [x] Edit the level list in the editor (add, remove, reorder).
- [ ] Click through Continue, New game, the level transition and the Project settings dialog in a desktop session.
- [x] Change level from `EngineApplication` at a frame boundary, never inside `Exit.onUpdate`. Replace the `EditorSession` Play snapshot too, so Restart reloads the current level. Show a level-complete screen between levels and the completion screen after the last.
- [x] Make `ProjectExports` validate and copy every level. Fix `PLAY.txt`, which names `bin/kotlin-graphic-engine` although the launcher is `bin/kotlin-game-engine`.
- [x] Save the current level and checkpoint ID on each checkpoint and level change, atomically, under `~/.kotlin-graphic-engine`, keyed by project ID.
- [x] Add Continue and New game to the title screen. Continue restores through `restoreCheckpoint`. That call also needs a spawn position, so share the calculation now inline in `PuzzleSystem.resolve`.
- [x] Replace "Restart game" with separate "Restart level" and "New game" actions. New game asks before replacing a save.
- [x] Handle a corrupt save (report it and offer New game) and a missing level or checkpoint (start that level, or the first). Smoke runs and editor Play never read or write saves.
- [x] Test level transitions, restart after a transition, save/reload, both failure cases, and export of a multi-level project. Split the sample into at least two levels, updating `SampleGenerator` (it rewrites generated rooms in the startup scene) and the playthrough tests.

Decision: saves record the level and checkpoint only. Crate positions and other object state are rebuilt from the scene, as checkpoint restart does today.

**Done when:** a player finishes level 1, quits in level 2 after a checkpoint, and Continue puts them back there, from an exported project.

Implemented December 22, 2026 (automated checks and smoke runs only). `GameDirectorTest` covers the "Done when" path without a window; the hands-on item above stays open. See `docs/VERIFICATION.md`.

## 21. Audio

Before this milestone, `WavAudioPlayer` loaded bundled classpath WAV files and could only play and stop.

- [ ] Confirm by ear on Linux: an exported project plays its music, and a door sound gets quieter and pans as the player walks away. Also try the sound preview, pickers and import in a desktop session.
- [x] Replace it with an OpenAL adapter (LWJGL), decoding WAV and, through the existing STB library, Ogg Vorbis. Keep running without an audio device and report why.
- [x] Extend `AudioOutput` with volume (master, effects, music), looping, a source position and a listener pose. `:audio` depends only on `:platform-api`, so `core` passes in the asset resolver.
- [x] Add audio as a project catalog type with import, preview, validation and export. `ProjectExports` must follow sound references, or exported games lose their sounds.
- [x] Make door and exit sounds configurable (today `audio/door.wav` and `audio/success.wav` are hardcoded). Add a sound-source component and per-level music.
- [x] Separate music from effects: pause and checkpoint restart stop effects but not the level's music.
- [x] Test with a fake output: requests, volume and pause rules, export. Downmix or reject stereo files used as positional sources.

**Done when:** an exported project plays its own music and a door sound that gets quieter and pans as the player walks away, confirmed by ear on Linux.

Implemented December 22, 2026 (automated checks and smoke runs only). The hands-on item above stays open. Volumes exist on `AudioOutput` and get their settings menu in milestone 22. See `docs/VERIFICATION.md`.

## 22. Settings, gamepad and packaging

- [x] Persist user settings (volumes, mouse sensitivity, fullscreen, V-sync, anti-aliasing, key bindings). Bindings can be changed in the menu, with conflicts reported. Precedence: command line, then saved settings, then defaults.
- [x] Make the Vulkan present mode follow the V-sync setting (the swapchain always uses FIFO today), with FIFO as the fallback.
- [x] Add a settings menu reachable from title and pause; Escape returns to the previous screen.
- [x] Add fullscreen to `WindowPort` for both backends, and make `Camera.sensitivity` configurable.
- [x] Add GLFW gamepad input: analog move and look with dead zones, jump, interact, throw, pause and menu navigation. Check that imgui-java 1.90.0 supports gamepad navigation before designing the menus around it.
- [x] Clamp the walk vector while adding analog movement. `PlayerController.update` adds forward and sideways without a limit, so diagonal walking is about 1.4 times faster by reading the code. Rerun the playthrough tests.
- [x] Add a `jpackage` app image task that bundles the runtime and the game project, keeping `-XstartOnFirstThread` on macOS. Build each platform's image on that platform; publish nothing from CI.

- [ ] In a desktop session, play with a physical gamepad including the menus, change settings and bindings in the menu, toggle fullscreen and V-sync while running, and restart the package to see the settings kept.

**Done when:** on a machine without a JDK, the Linux package starts, plays with a gamepad or keyboard, and keeps its settings after restart. Windows and macOS packages are listed as unverified until run.

Implemented December 28, 2026 (automated checks and Linux smoke runs only). The hands-on item above stays open, so "Done when" is not yet confirmed. imgui-java 1.90.0's own gamepad polling crashes the process, so the engine forwards the gamepad to ImGui itself (see `docs/ARCHITECTURE.md`). Anti-aliasing joined the settings in milestone 23. The Windows and macOS packages have not been built or run. See `docs/VERIFICATION.md`.

## 23. Mipmaps, anti-aliasing and transparency

- [x] Mipmaps, both backends. OpenGL generates them but samples with `GL_NEAREST`, so they are unused; Vulkan creates one level. Cover sRGB color textures and linear normal maps, check Vulkan blit support, and decide per texture whether close-up filtering stays pixelated.
- [x] MSAA with a setting (off, 2x, 4x), limited to what the device supports. In Vulkan every scene-pass pipeline (meshes, skybox, outline) uses the same sample count and resolves into the sampled image. In OpenGL handle both the window and the editor framebuffer.
- [x] Transparency with opaque, mask and blend modes, set on materials and imported from glTF `alphaMode`. Draw blended objects back to front without depth writes, and define their shadows (mask casts cut-out shadows, blend casts none). Keep the offscreen target's alpha at 1, because Vulkan game mode draws that image through ImGui.
- [x] Recompile the packaged SPIR-V, compare screenshots and GPU time across backends, and update the feature matrix.

**Done when:** distant floors no longer shimmer, edges are smooth at 4x, and a fence with cut-out texture and a glass pane render the same way under both backends.

- [ ] In a desktop session, walk the sample and confirm that distant floors no longer shimmer, edges are smooth at 4x, and the room 3 fence and glass pane look right while moving. Change anti-aliasing from the menu.

Implemented December 29, 2026 (automated checks and Linux screenshots only). The hands-on item above stays open, so "Done when" is not yet confirmed: shimmer only shows in motion. Vulkan builds mip levels with blits where the format supports it, except for textures with transparency, which use the alpha-weighted CPU chain that OpenGL uses for everything. The OpenGL backend is frozen from here on: new rendering features go into Vulkan only. The comparison also found and fixed normal maps lit inverted under Vulkan since milestone 17. See `docs/VERIFICATION.md`.

## Later candidates

These remain options for a later cycle, not commitments.

| Direction | Candidate and reason to schedule it |
| --- | --- |
| Character games | Skinned meshes, animation blending, navigation and AI once a game needs characters beyond the player. |
| Appearance | Richer materials, particles; HDR/bloom requires an HDR target and tone mapping. Extend from the milestone 19 visual target. |
| Larger worlds | Instancing, level of detail and streaming when representative scenes exceed measured frame or memory budgets. |
| Additional backends | Consider APIs beyond OpenGL and Vulkan only when a target platform or game requires them; use the boundaries proven by milestones 12–14. |

Networking, a full ECS redesign, nested prefabs, and a general scripting/visual-graph system need a concrete game requirement before scheduling.

## Completion checks for milestones 1–6 (historical)

- [x] Implement milestones 4–6 and tick completed tasks.
- [x] Review each major update, fix findings, and record them in the verification notes.
- [x] Pass the build and regression suite.
- [x] Verify packaged gameplay and editor launches outside the checkout on Linux.
- [x] Document the measured scene, target machine, launch controls, and remaining verification limits.
