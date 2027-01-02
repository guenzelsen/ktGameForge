# KtGameForge

See [Architecture](docs/ARCHITECTURE.md) for the current runtime structure, package responsibilities, data flow, and resource ownership.

The [wiki](wiki/index.md) explains how to work with the engine and add code. GitLab Pages publishes it (`.gitlab-ci.yml`).

The demo uses JDK 25 and a Vulkan-capable desktop for the editor. From the repository root, run:

```sh
./gradlew build
./gradlew run
```

On Windows, use `gradlew.bat build` and `gradlew.bat run`. The Gradle launch task adds the required first-thread JVM option on macOS.

The editor starts with an overview of your game projects, the most recently opened first. **New project** creates one, optionally as a repository **With Kotlin code**, with an empty level or a small example; **Add existing** and **Scan folder** list projects you already have; **Open** (or a double-click) and **Play** start the selected one. Games with their own code are built and started through their Gradle wrapper, and their output is kept in `~/.kt-game-forge/logs`. **File → Project overview** returns to the list. `--project` and `--scene` skip it.

Bundled assets load from the application classpath, so the installed application can launch outside the repository. You can start with a saved scene using `--scene=/absolute/path/to/level.scene.json`. In the Scene Hierarchy panel, use New, Open, Save, and Save As; Open and Save As accept a path in the Scene path field. An asterisk marks unsaved scene edits. Scene files use version 3 (version 1–2 files migrate on load) and refer to assets by paths under `modules/runtime/src/main/resources` (for example, `models/cactus_tall.obj`). LWJGL natives are selected for Linux, macOS, and Windows. Linux startup and clean shutdown passed; macOS and Windows desktop runs still need verification.

Use **New Project** in Scene Hierarchy to create a folder with `project.json`, `assets/`, and `scenes/main.scene.json`. **Open Project** accepts the folder or its `project.json`. The Assets panel imports OBJ and glTF models, PNG/JPEG textures and WAV/Ogg Vorbis sounds using an absolute source path. An OBJ import copies its referenced MTL files and diffuse textures into the project. Missing dependencies and unsupported MTL texture options are reported. Each import receives its own asset folder, so identical source filenames can coexist. Search and Type filter the project catalog; select a model for a wireframe preview and insertion, or a texture for a thumbnail and assignment. Rename asset changes its catalog display name while preserving the stable ID. Edit a copied file inside `assets/`, then select **Reimport** to refresh it; failed reimport leaves the previous live resource in place. Multiple unnamed or identically named meshes cannot be imported because their scene references would be ambiguous.

Open a relocated project with `--project=/absolute/path/to/project-folder` from an installed distribution, or use Open Project in the editor. `--scene` can override the project's startup scene. Project scenes store `asset:<UUID>` references; bundled classpath paths also work. Save the scene after inserting assets. The project folder contains the files needed to move and reopen it.

Use **Validate / Export Project** in Scene Hierarchy after saving. Validation reports missing scene targets, objective doors, project assets, sounds, prefab files, and model dependencies. Export copies every level and their required catalog assets and model dependencies to a new folder, with `PLAY.txt` instructions for playing, editing and packaging it from the repository that exported it. The command-line equivalent is `bin/kt-game-forge --project=/path/to/source --export-project=/path/to/new-folder`; export runs without opening a window. The destination must be new and outside the source project.

To check startup, rendering, and normal resource cleanup on a desktop, run `./gradlew run --args="--smoke-test"` (or `gradlew.bat run --args="--smoke-test"` on Windows). It closes after 60 rendered frames and prints a completion message after cleanup.

Gradle shortcuts (group `engine`, see `./gradlew tasks --group engine`): `playSample` and `editSample` open `samples/linked-rooms` in the game or editor; `smokeTest`, `editorSmokeTest` and `gameplaySmokeTest` run the smoke checks; `physicsBenchmark`, `editorBenchmark` and `vulkanProbe` run the diagnostics. They have fixed arguments; use `./gradlew run --args="..."` for custom flags.

In IntelliJ, use the Gradle `run` task to launch the engine. A generated `MainKt.main()` task can use a different JVM from Gradle's configured toolchain. If the process exits with `SIGSEGV` in `libjvm.so`, inspect its `hs_err_pid*.log`; this is a JVM/native crash, not a Kotlin exception. Java 21 can run Gradle while the JDK 25 toolchain remains installed for compilation and the engine process. On Linux, set IntelliJ's Gradle JVM to Java 21 and run the `run` task, or use `JAVA_HOME=/path/to/jdk-21 ./gradlew run --args="--smoke-test"`. A repeatable VM crash or filesystem checksum error needs a host storage/memory check before relying on the build.

## Graphics backend boundary

`graphics.port.GraphicsPort` defines frame rendering of a `RenderScene`, diagnostics, screenshots, and viewport creation. `GraphicsResourceFactory` uploads CPU `MeshData` and creates textures and skyboxes. Scene objects keep only `MeshResource`, `TextureResource`, and `SkyboxResource` references; `AssetManager` owns and closes those shared resources. `graphics.port.GuiBackend` handles ImGui frame submission. `core.KtGameForge` wires the Vulkan adapters for editor and game.

The editor uses a GLFW window, a Vulkan scene image, and a local Vulkan ImGui renderer. Launch it with `./gradlew run --args="--project=samples/linked-rooms"` or `bin/kt-game-forge --project=/path/to/project`. If Vulkan cannot start, the launch fails with the reason. Standalone `--game` uses the same renderer (for example `bin/kt-game-forge --game --project=/path/to/project`). Vulkan shader reload reads `vulkan/scene.vert` and `vulkan/scene.frag` from the shader directory and compiles them at runtime with shaderc. `AutoCloseable` gives resource owners an explicit release method; callers close resources before the graphics device is destroyed.

The smaller `--vulkan-probe` (`graphics.vulkan.VulkanProbe`) remains available for device and renderer checks. It displays a textured, depth-tested Vulkan mesh and sampled scene image, then exercises resize and restore. Vulkan shaders are compiled from `modules/runtime/src/main/resources/shaders/vulkan/*.vert` and `*.frag` into packaged SPIR-V with `scripts/compile-vulkan-shaders.sh` (requires `glslc`); run it after editing a Vulkan shader.

## Level editor

The application starts in Edit mode with docked Hierarchy, Inspector, Assets, and Viewport panels. Drag panel tabs to rearrange them; the layout is saved in `~/.kt-game-forge/layout.ini`. Camera position and the project list are saved in `~/.kt-game-forge/editor.json`.

- Create an Empty, Cube, or Floor in the hierarchy. Rename it in the Inspector, duplicate or delete it with the hierarchy buttons, and choose its Parent in the Inspector. Use the Preserve world checkbox to keep the world transform when changing Parent or dragging a hierarchy item onto another item or Scene root. Cycles, zero-scale parents, and transforms requiring shear are rejected with a visible error.
- Click a bundled model in Assets to insert all its meshes as a hierarchy. Bundled OBJ resources remain available beside project imports. Add OBJ/MTL files under `modules/runtime/src/main/resources/models` and rebuild only when extending the bundled catalog.
- Select objects in the hierarchy or click their bounds in the viewport. Ctrl-click toggles multiple objects; the last selected object is active for the Inspector. Find objects filters the hierarchy while keeping matching ancestors visible. Focus selected (or F in the viewport) frames the selected group. The nearest mesh identifies the object to select and outline in orange. Imported models are selected as a whole; expand their hierarchy entries to select individual meshes. Empty hierarchy/viewport space clears selection.
- Use Move, Rotate, or Scale handles. Multiple selected roots transform around their average world position; group rotation and scale use world axes. Duplicate and Delete act on selected roots in one undo step. Local toggles between local and world axes; Snap enables the Step increment (world units, degrees, or scale increments for the selected operation). The Inspector also accepts numeric transforms. Transforms use translation, XYZ Euler rotation, and scale; arbitrary shear is not represented.
- Undo and Redo restore scene edits, including creation, duplication, deletion, parenting, names, transforms, and gravity. A continuous drag is one history entry. History holds the last 100 edits and resets on New/Open; saving preserves it.
- Grid, Colliders, Raycasts, and Light toggle overlays. Raycasts shows the last viewport selection ray; Light marks scene light objects.

Ctrl+S saves, Ctrl+Z undoes, Ctrl+Shift+Z or Ctrl+Y redoes, Ctrl+D duplicates, and Delete removes the selection while the hierarchy or viewport is active. Shortcuts yield to text fields. Closing or switching projects asks whether to save unsaved edits. Saved scenes and project catalogs use atomic replacement; a `.recovery` sidecar is offered on reopening and never overwrites the saved scene automatically. Work on an untitled scene is kept in the user state directory and offered at the next editor start, whatever project is open.

Hold the right mouse button over the viewport to look around with the independent editor camera. While holding it, use WASD to fly and Q/E to descend/ascend. Editing never runs physics.

Play starts a scene snapshot with the player at the saved Player spawn position (Viewport → Rendering settings). Click the viewport to capture the pointer. Pause freezes simulation; Step advances one 1/60-second update while paused; Play resumes it. Stop restores the editable scene and its undo history. Editing and file actions are disabled during playback. Escape releases the pointer to access controls.

## Gameplay controls

- `Tab`: toggle pointer capture; `Escape`: release it.
- `W`, `A`, `S`, `D`: walk while the pointer is captured.
- Mouse movement: look around while captured.
- `Space`: jump.
- `E`: pick up or drop an explicitly interactable dynamic body within four units ahead of the camera.
- Left mouse button: throw a held object.

In the standalone game (`--game`) the title screen starts play, `Escape` opens the pause menu (resume, restart from the last checkpoint, restart the level, new game, quit), a level-complete screen leads to the next level, and a completion screen follows the last exit. The menus list the current key bindings.

## Settings and gamepad

**Settings** on the title or pause screen sets the volumes, mouse sensitivity, fullscreen, V-sync, anti-aliasing (off, 2x, 4x, as far as the device supports) and the key bindings; `Escape` (or B) returns. Click an action and press its new key, or a mouse button for Throw. A game's own actions are listed below the built-in ones. Actions sharing a key are marked. Escape and Tab are reserved. Choices are saved in `~/.kt-game-forge/settings.json`.

The command line wins over saved settings and is not saved: `--fullscreen` / `--windowed`, `--vsync` / `--no-vsync`, `--msaa=1|2|4`, `--mouse-sensitivity=0.02..0.5`, `--master-volume=`, `--effects-volume=`, `--music-volume=` (0 to 1), and `--input=` for bindings.

A project can turn gamepad support off under **File → Project settings**. Otherwise a gamepad with a standard mapping works beside keyboard and mouse: left stick walks, right stick looks, A jumps, X picks up or drops, RB or RT throws, Start pauses. In menus the stick or D-pad moves, A selects and B goes back.

## Native package

`./gradlew packageApp` builds `build/jpackage/kt-game-forge`, a folder with the game, its own Java runtime and the sample project; players need no JDK. In a game repository it packages that game and its code under the repository's name. Start it with `bin/kt-game-forge` on Linux (`kt-game-forge.exe` on Windows, `kt-game-forge.app` on macOS). `-PgameProject=<folder>` packages another project. Build each platform's package on that platform. Only the Linux package has been run. The macOS package does not include a Vulkan loader, so it needs one installed (for example from the Vulkan SDK); the Windows launcher has no console, so a startup error is not shown.

## Levels and saved progress

While the engine is in development, file formats change without backward compatibility: a project, scene or prefab in an older format is rejected with an error and left untouched.

A project plays its levels in order. Set the game title and the level order in the editor under **File → Project settings**; a level is any scene saved in the project's `scenes/` folder.

The game saves the current level and the last checkpoint to `~/.kt-game-forge/saves/<project ID>.json`. The title screen then offers **Continue** and **New game**, and finishing the last level removes the save. Crates and other objects are not saved: the level is rebuilt from its scene, as a checkpoint restart does. The editor, smoke runs, and runs with `--scene` neither read nor write saves.

For a headless 520-object edit benchmark, run `./gradlew run --args="--editor-benchmark"`.

For an editor integration smoke check, run `./gradlew run --args="--editor-smoke-test"`. It exercises editing/history with GPU assets, scene saving, and Play/Pause/Step/Stop, checks the graphics backend, and closes after 60 frames. Add `--screenshot=/absolute/path/editor.png` to capture the final rendered frame. Regression tests cover hierarchy cycles, snapshot history, Play isolation, and gizmo matrix conversion. Automated smoke checks do not replace hands-on testing of every mouse gesture on each desktop platform.

For editor layout checks, add `--window=1280x720` or `--window=1920x1080` and optionally `--ui-scale=1.5` or `--ui-scale=2` to the run arguments. Without `--ui-scale`, the editor uses the display's content scale at startup. View → Reset Layout restores the default docking arrangement.

## Play the linked rooms sample

The distribution includes `samples/linked-rooms`. Open it with `bin/kt-game-forge --editor --project=/path/to/samples/linked-rooms`, or start the game with `--game --project=/path/to/samples/linked-rooms`. Level 1 has two linked room prefabs, each with an independent crate, plate, and gate, and a gold checkpoint after room 1; level 2 has three rooms with a throw over a fence, a crate stack, and a moving platform. **Restart** rebuilds the puzzle objects from the level's scene and places the player at the last checkpoint. The project uses an imported textured OBJ panel and can be exported through the editor or command line.

## Play the pressure-plate demo

`./gradlew run --args="--game"` launches the bundled room without editor panels. Look down at the brown crate, press E to pick it up, carry it over the green plate, and press E to drop it. The red door rises while the crate occupies the plate. Walk through to the blue exit. Escape releases the pointer for Restart and Exit. In the editor, Stop restores the editable scene; Play starts it again.

`modules/runtime/src/main/resources/engine.properties` selects the bundled `startupScene` for `--game` without a project and the default `mode=editor` (or `game`). Rebuild after changing bundled settings. `--config=/path/engine.properties` loads an external override; `--scene=/path/level.scene.json` overrides the scene. `--editor` and `--game` override the configured mode.

Optional `--input=/path/actions.properties` overrides `forward`, `back`, `left`, `right`, `jump`, `interact` with GLFW integer key codes, `throwButton` with a GLFW mouse-button code, a game's own actions by their ID (such as `my-game/Controls.BOOST`), and `interactionDistance` in world units. For example, `interact=70` binds pickup to F. The HUD describes the current bindings and shows a pickup/drop prompt for a reachable interactable body. The object's Interactable distance also limits pickup. Editor fly-camera bindings are unchanged.

## Components, prefabs and appearance

**Sound.** Select a sound in Assets to see its format and play it. Add a `soundSource` component to make an object emit a sound while the game runs (volume, range in world units, loop); doors and exits have a Sound choice in their behavior settings, and Scene Settings chooses the level music. Positional sounds fade out towards their range and pan with the camera; stereo files used this way are mixed to mono. Pause stops effects but not the music. Without an audio device the game runs silently and the HUD says why.

The Inspector adds/removes meshRenderer, collider, rigidBody, light, interactable, behavior and soundSource components. Colliders expose local center/half-extents and layer/mask bits. A rigid body selects static, dynamic or trigger; trigger volumes emit enter/exit events without blocking movement. MeshRenderer exposes texture, tint, specular strength, shininess and the alpha mode: **opaque**; **mask**, which cuts away pixels below the alpha cutoff, also from the shadow; or **blend**, which mixes the surface with what lies behind and casts no shadow. Opacity scales the texture alpha of masked and blended surfaces, and glTF materials set all three on import. Blended objects are sorted as a whole, so intersecting ones can look wrong. Textures are mipmapped and pixelated close up; tick **Smooth filtering** on a project texture to blend its texels instead. Imported OBJ diffuse textures resolve relative to the model, including MTL references; include their images in resources before rebuilding.

Behaviors extend `Behavior` and are provided by a `GameModule`, marked with `@GameBehavior`, or added with `behavior(name, factory)` in the block of `KtGameForge.run`. Hooks are `onCreate`, `onUpdate`, `onDestroy`, `onEnter` and `onExit`. Hooks run during simulation, with destruction on removal/replacement. Built-ins are pressurePlate, door, checkpoint, and exit. Set the plate's Target to a door object and set the door's travel distance. Scene Hierarchy → Scene objectives edits ordered instruction text, target doors, exit instruction, and completion text; these scene settings control the gameplay HUD. Component configuration is saved; temporary runtime state is restored through Play/Stop snapshots.

Assets offers **Save selected prefab**, **Instantiate linked**, and **Instantiate copy**. For a portable project prefab, save its single-root JSON document under the project's `assets/` folder; it receives a catalog ID and appears as **Insert linked**. Linked instances keep stable source IDs, remap internal door/plate targets independently, and record property overrides in the scene. Select a linked object to see its overrides and use **Revert instance**, **Apply to prefab**, **Refresh linked instances**, or **Unpack**. Apply to prefab and the other instance actions participate in Undo/Redo. Source edits are refreshed when a scene reopens; missing prefab files leave the saved instance visible with a diagnostic. Source changes to a property already overridden by an instance keep the instance value. Use **Instantiate copy** for an independent copy. Reparenting a linked child requires unpacking first.

Create an Empty and add Light for a point or directional light. Up to eight lights render; the first directional light casts shadows. Directional rays follow local -Z. Viewport → Rendering settings controls shadow resolution (512–4096), bias, coverage and player spawn. The fixed shadow volume is centered on the saved spawn, so moving the camera does not shift its texel grid. Keep the level inside its coverage. Colors and texture inputs are sRGB, lighting uses linear values, and the LDR output is encoded once; no HDR target or tone-mapping pass is used.

Reload shaders reads `vulkan/scene.vert` and `vulkan/scene.frag` from the Shader directory field. The default is the engine checkout's `modules/runtime/src/main/resources/shaders`, wherever the editor was started from; outside a checkout, enter an absolute directory. Compile errors appear in the viewport settings and retain the last working shaders.

The viewport reports frame interval, scene physics time, actual scene draw calls/triangles (including shadows and selection), and culled meshes. Culling can be toggled for comparison. See [verification](docs/VERIFICATION.md) for the latest test results, renderer features, and known limits.

## Distributions

Run `./gradlew build installDist`. ZIP/TAR packages are in `build/distributions`; the installed launcher is `build/install/kt-game-forge/bin/kt-game-forge`. Extract the package built for your OS, install JDK 25, and run `bin/kt-game-forge --game` (Windows: `bin\kt-game-forge.bat --game`). Models, textures, shaders, prefabs, default sounds and scenes are bundled in the JAR; the working directory may be anywhere. The CI matrix builds the packages on each platform (`build` includes `distZip` and `distTar`) but does not publish them; build the archive for your platform locally.

From the installed directory, run `bin/kt-game-forge --smoke-test --gameplay-smoke-test --game` to verify the puzzle, restart, shader recovery, rendering and cleanup. Add `--screenshot=/absolute/path/game.png` to capture the final frame. `--physics-benchmark` runs the reproducible 1,000-collider benchmark without a window.

Smoke runs report frame interval, CPU frame work, and GPU scene time as mean/p50/p95/p99/max, plus JVM heap and process RSS. `--frame-samples=N` measures N frames after the 10 warmup frames (default 50). Smoke runs disable V-sync; add `--vsync` to measure with it. `--soak-test` (editor, with `--smoke-test`) cycles Play, Stop, shader reload, and project model reimport every 120 frames; combine it with `--vulkan-resize-smoke`, which resizes the Vulkan window every 40 frames.
