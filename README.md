# Kotlin graphic engine

The demo uses JDK 25 and a desktop with OpenGL. From the repository root, run:

```sh
./gradlew build
./gradlew run
```

On Windows, use `gradlew.bat build` and `gradlew.bat run`. The Gradle launch task adds the required first-thread JVM option on macOS.

The bundled sample scene and its assets load from the application classpath, so the installed application can launch outside the repository. You can start with a saved scene using `--scene=/absolute/path/to/level.scene.json`. In the Scene Hierarchy panel, use New, Open, Save, and Save As; Open and Save As accept a path in the Scene path field. An asterisk marks unsaved scene edits. Scene files use version 1 and refer to assets by paths under `src/main/resources` (for example, `models/cactus_tall.obj`). LWJGL natives are selected for Linux, macOS, and Windows. Linux startup and clean shutdown passed; macOS and Windows desktop runs still need verification.

To check startup, rendering, and normal resource cleanup on a desktop, run `./gradlew run --args="--smoke-test"` (or `gradlew.bat run --args="--smoke-test"` on Windows). It closes after 60 rendered frames and prints a completion message after cleanup.

## Level editor

The application starts in Edit mode with docked Hierarchy, Inspector, Assets, and Viewport panels. Drag panel tabs to rearrange them; the default layout is restored on launch.

- Create an Empty, Cube, or Floor in the hierarchy. Rename it in the Inspector, duplicate or delete it with the hierarchy buttons, and choose its Parent in the Inspector. Reparenting preserves local transform values; cycles are rejected with a visible error.
- Click a model in Assets to insert all its meshes as a hierarchy. The browser lists bundled OBJ resources; add OBJ/MTL files under `src/main/resources/models` and rebuild to extend the catalog. References survive saving and reopening, including in packaged distributions.
- Select objects in the hierarchy or click their bounds in the viewport. The nearest mesh identifies the object to select and outline in orange. Imported models are selected as a whole; expand their hierarchy entries to select individual meshes. Empty hierarchy/viewport space clears selection.
- Use Move, Rotate, or Scale handles. Local toggles between local and world axes; Snap enables the Step increment (world units, degrees, or scale increments for the selected operation). The Inspector also accepts numeric transforms. Transforms use translation, XYZ Euler rotation, and scale; arbitrary shear is not represented.
- Undo and Redo restore scene edits, including creation, duplication, deletion, parenting, names, transforms, and gravity. A continuous drag is one history entry. History holds the last 100 edits and resets on New/Open; saving preserves it.
- Grid, Colliders, Raycasts, and Light toggle overlays. Raycasts shows the last viewport selection ray; Light marks the renderer's existing fixed light.

Hold the right mouse button over the viewport to look around with the independent editor camera. While holding it, use WASD to fly and Q/E to descend/ascend. Editing never runs physics.

Play starts a scene snapshot with the player at the editor camera. Click the viewport to capture the pointer. Pause freezes simulation; Step advances one 1/60-second update while paused; Play resumes it. Stop restores the editable scene and its undo history. Editing and file actions are disabled during playback. Escape releases the pointer to access controls.

## Gameplay controls

- `Tab`: toggle pointer capture; `Escape`: release it.
- `W`, `A`, `S`, `D`: walk while the pointer is captured.
- Mouse movement: look around while captured.
- `Space`: jump.
- `E`: pick up or drop a gravity enabled object ahead of the camera.
- Left mouse button: throw a held object.

For an editor integration smoke check, run `./gradlew run --args="--editor-smoke-test"`. It exercises editing/history with GPU assets, scene saving, and Play/Pause/Step/Stop, checks OpenGL errors, and closes after 60 frames. Add `--screenshot=/absolute/path/editor.png` inside the args string to capture the final rendered frame. Regression tests cover hierarchy cycles, snapshot history, Play isolation, and gizmo matrix conversion. Automated smoke checks do not replace hands-on testing of every mouse gesture on each desktop platform.
