# Game engine development agenda

The first playable milestone is complete: a pressure-plate level can be built in the editor, saved, reopened, played, and restarted without editing Kotlin code.

This agenda is based on a source review on September 25, 2026. Milestones are ordered by dependency; they are not time estimates. Milestones 4–6 were implemented and reviewed on September 27, 2026; Linux runtime verification and measurements are recorded in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Current foundation

- OpenGL rendering with textured meshes, basic ambient/diffuse/specular lighting, and a skybox.
- Assimp model loading, including mesh geometry and diffuse material colors.
- Scene objects with IDs, parent/child relationships, and local/world transforms.
- AABB collisions, gravity, raycasts, walking, jumping, and object pickup/throwing.
- ImGui scene hierarchy and an inspector for transforms and gravity.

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

Make editor changes persistent. Currently, the demo scene is constructed in `Main.kt`.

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

## Feature candidates after the first playable milestone

Choose these according to the game you want to build:

| Direction | Features to explore |
| --- | --- |
| Character games | Skeletal animation, animation blending, capsule controller, navigation and AI |
| Physics games | Robust contact resolution, swept collision detection, joints, mature rigid-body physics integration |
| Outdoor scenes | Terrain, foliage instancing, fog, level of detail, day/night cycle |
| Visual effects | Particles, normal mapping, physically based materials, bloom |
| Larger projects | Asset import pipeline, hot reload, prefab overrides, scene streaming |

Networking and a full ECS redesign should follow a concrete game requirement. Reassess priorities after the pressure-plate demo exposes the engine's actual limitations.

## Completion checks

- [x] Implement milestones 4–6 and tick completed tasks.
- [x] Review each major update, fix findings, and record them in the verification notes.
- [x] Pass the build and regression suite.
- [x] Verify packaged gameplay and editor launches outside the checkout on Linux.
- [x] Document the measured scene, target machine, launch controls, and remaining verification limits.
