# Game engine roadmap

The first playable milestone is complete: a pressure-plate level can be built in the editor, saved, reopened, played, and restarted without editing Kotlin code.

Updated after a source review and planning discussion on September 28, 2026. The chosen direction is **level creation: external assets, better editor tools, and reusable prefabs**. Milestones 8–10 describe proposed implementation scope in dependency order, not time estimates. Milestones 1–7 are completed history; Linux runtime verification and measurements are recorded in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Next target

Build and share a small level using imported assets and reusable room or puzzle prefabs, without rebuilding the engine. The next step is milestone 8: faster and safer editing of the project assets and scenes introduced in milestone 7.

| Order | Milestone | User-visible result |
| --- | --- | --- |
| 7 | Project folders and external assets | Import models and textures, reopen the project, and move it to another directory. |
| 8 | Faster and safer level editing | Find and arrange groups of objects, recover work, and keep a preferred editor layout. |
| 9 | Linked prefabs | Update a reusable room or puzzle while preserving intentional instance edits. |
| 10 | Build and share a larger sample | Export a playable project with all required assets and verify the complete workflow. |

## Current foundation

- OpenGL rendering with textured meshes, basic ambient/diffuse/specular lighting, and a skybox.
- Assimp model loading, including mesh geometry and diffuse material colors.
- Scene objects with IDs, parent/child relationships, and local/world transforms.
- AABB collisions, gravity, raycasts, walking, jumping, and object pickup/throwing.
- Component-based gameplay, versioned scene persistence, and independent prefab copies.
- Docked ImGui editor with asset browsing, component/material inspection, gizmos, undo/redo, and isolated Play mode.
- Editable lights, directional shadows, shader reload, rendering diagnostics, and packaged game mode.

Current limits motivating the next milestones: assets come from the classpath catalog generated at build time; prefab instances lose their source relationship; selection holds one object; undo stores whole-scene snapshots; and scene simulation directly coordinates the sample puzzle.

The Gradle entry point and LWJGL native selection cover Linux, macOS, and Windows. The corresponding notes in `AGENTS.md` have been updated. Linux startup and shutdown passed; macOS and Windows runtime checks remain.

## 1. Stabilize the foundation

Make the existing demo a dependable base for new features.

- [x] Fix resource ownership and shutdown: release GPU and ImGui resources before destroying the window/context, remove duplicate cactus cleanup, and release the skybox texture, renderer cube mesh, and imported Assimp scene.
- [x] Introduce a fixed physics timestep with a bounded catch-up loop, and move both object and player simulation onto it. Make drag and friction independent of render frame rate.
- [x] Compute world AABBs from transformed mesh bounds, including rotation and parent transforms. Separate object collider offsets from the player's camera-relative collider assumptions.
- [x] Cover raycasts parallel to box faces and rays starting inside a box with focused tests.
- [x] Fix hierarchy selection clearing on object clicks and route keyboard/mouse input consistently between the editor and gameplay.
- [x] Add a test dependency and tests for transforms, bounds, and collision edge cases; run them in a build workflow.
- [x] Document setup and controls, update stale repository notes, and check launch/shutdown on Linux.

Progress: setup and controls are documented, and repository notes are updated. `./gradlew build --offline --no-daemon` passes. The Linux desktop smoke test (`./gradlew run --args=--smoke-test --offline --no-daemon`) rendered 60 frames and shut down cleanly on three consecutive runs. A three-platform build workflow is configured; macOS and Windows desktop smoke runs remain unverified and are outside this milestone's verification scope.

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

Progress: the editor now provides hierarchy actions, a bundled-model asset browser, a docked framebuffer viewport with an independent fly camera, bounds-based picking and a silhouette outline, ImGuizmo transform handles with snapping/local/world modes, snapshot undo/redo, isolated Play/Pause/Step/Stop, and optional overlays. `./gradlew build --offline --no-daemon` passes, including eight focused editor regression tests. The Linux editor integration smoke check passed all editing/history/save/playback assertions, rendered 60 frames without OpenGL errors, and shut down cleanly. Its screenshot was visually inspected. Full hands-on mouse/keyboard interaction coverage and macOS/Windows desktop checks remain unverified. The asset browser uses bundled OBJ resources; arbitrary external asset import is not included.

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

Progress: frame/physics timings, submitted draw/triangle counts and culled-object counts are visible in the viewport. Frustum culling and measured sweep-and-prune overlap detection are implemented. The 1,000-collider benchmark reduced candidate checks from 499,500 to 4,500; the demo's 21 submissions do not justify instancing. ZIP/TAR distributions include assets and documentation; the installed Linux game and editor both passed from `/tmp`. Startup configuration, external overrides, and `--game` launch without editor panels are supported. Build and 31 regression tests pass. Platform/methodology details and performance baselines are documented in [docs/VERIFICATION.md](docs/VERIFICATION.md); macOS/Windows desktop checks remain unverified.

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

Progress: project catalogs store UUID references and relative files; existing bundled paths still load. OBJ, MTL, and diffuse texture imports, searchable asset folders and previews, texture assignment, and explicit reimport are implemented. The build and regression suite pass. A packaged Linux launcher rendered a project scene containing a textured OBJ from `/tmp` and rendered it again after the project folder was copied to a different location; both 60-frame runs shut down cleanly. Automated tests cover dependency errors, duplicate source names, ID-preserving rename, failed reimport, legacy scenes, and relocation. Hands-on clicking through every new editor control and macOS/Windows runtime checks remain unverified.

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

- [ ] Preserve prefab asset identity and stable IDs for objects within the prefab when instantiating it. Keep independent-copy instantiation available.
- [ ] Track instance property overrides and show them in the inspector. Support revert, explicit apply-to-prefab, and unpack actions with undo.
- [ ] Propagate prefab changes to instances while preserving overrides. Define behavior for deleted source objects, added/removed components, missing prefab assets, and conflicting edits.
- [ ] Remap internal object references per instance and validate external references. Show missing targets through object pickers and scene diagnostics.
- [ ] Version prefab/scene data and migrate existing independent copies without inventing a source link. Start with one level of prefab instances; nested prefabs follow only when needed.
- [ ] Test propagation, apply/revert, undo, save/reopen, and Play/Stop with two instances whose internal door/plate links must remain separate.

**Supporting refactoring:** `ComponentFile` currently puts all component settings in one record, and duplication/prefabs each remap `target` themselves. Introduce component-specific serialization/validation and shared reference traversal before adding override paths. Specify stable property identifiers and migration rules so later component changes cannot silently invalidate saved overrides.

**Depends on:** project asset identity from milestone 7 and edit transaction handling from milestone 8.

**Done when:** place two instances of a room prefab, override a material in one, change the source room, and verify both instances update while the material override and independent gameplay links survive save/reopen.

## 10. Build and share a larger sample

Use a level with several connected rooms to prove the new authoring workflow.

- [ ] Move pressure-plate/door coordination and puzzle status out of generic `Scene` simulation into a sample gameplay coordinator or behaviors. Preserve the existing demo, including multiple plates controlling one door.
- [ ] Add reusable interaction prompts and configurable objectives so the HUD can describe the authored level and current input bindings.
- [ ] Author several rooms using imported assets and linked puzzle prefabs; include a checkpoint/restart flow with clearly defined reset behavior.
- [ ] Add project validation for missing assets and broken object references, followed by export of the startup scene, required assets/prefabs, and launch configuration for the existing game distribution.
- [ ] Verify the exported project launches outside the checkout and source project directory. Record editor responsiveness, rendering/physics measurements, and manual import/edit/prefab/play checks.
- [ ] Complete Windows/macOS desktop checks where supported machines are available; report unverified platforms explicitly. Check audible output and hands-on editor input as part of release verification.

**Done when:** another person can open the project in the installed editor or launch its exported game, complete the rooms, restart at the documented checkpoint, and exit cleanly without access to the author's source assets.

## Later candidates — choose after the authoring milestone

These remain options, not commitments for milestones 7–10.

| Direction | Candidate and reason to schedule it |
| --- | --- |
| Import and iteration | glTF with node transforms/materials, then animation; automatic asset reload after explicit reimport is reliable. The current loader reads mesh arrays without traversing node transforms, so format support needs more than another file extension. |
| Physics reliability | Swept collision tests for fast throws and thin walls, contact resolution and stable stacking. Current movement checks the destination box and rolls back an axis on collision; reproduce failures before choosing incremental fixes or a physics library. |
| Physics performance | Extend broad-phase queries to movement and raycasts if profiling justifies it. Current overlap events use `BroadPhase`, while movement collision checks and raycasts still scan scene objects. |
| Character games | Capsule movement, slopes/steps, animation blending, navigation and AI once the sample needs characters. |
| Appearance | Normal maps, richer materials, particles and fog; HDR/bloom requires an HDR target and tone mapping. Choose a visual target before expanding the renderer. |
| Larger worlds | Instancing, level of detail and streaming when representative scenes exceed measured frame or memory budgets. |
| Additional backends | Use the existing graphics ports if another backend becomes a project requirement; validate the boundary with that implementation. |

Networking, a full ECS redesign, nested prefabs, and a general scripting/visual-graph system need a concrete game requirement before scheduling.

## Completion checks for milestones 1–6 (historical)

- [x] Implement milestones 4–6 and tick completed tasks.
- [x] Review each major update, fix findings, and record them in the verification notes.
- [x] Pass the build and regression suite.
- [x] Verify packaged gameplay and editor launches outside the checkout on Linux.
- [x] Document the measured scene, target machine, launch controls, and remaining verification limits.
