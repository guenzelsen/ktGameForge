# Kotlin graphic engine

The demo uses JDK 25 and a desktop with OpenGL. From the repository root, run:

```sh
./gradlew build
./gradlew run
```

On Windows, use `gradlew.bat build` and `gradlew.bat run`. The Gradle launch task adds the required first-thread JVM option on macOS.

The bundled sample scene and its assets load from the application classpath, so the installed application can launch outside the repository. You can start with a saved scene using `--scene=/absolute/path/to/level.scene.json`. In the Scene Hierarchy panel, use New, Open, Save, and Save As; Open and Save As accept a path in the Scene path field. An asterisk marks unsaved inspector edits. Scene files use version 1 and refer to assets by paths under `src/main/resources` (for example, `models/cactus_tall.obj`). LWJGL natives are selected for Linux, macOS, and Windows. Linux startup and clean shutdown passed; macOS and Windows desktop runs still need verification.

To check startup, rendering, and normal resource cleanup on a desktop, run `./gradlew run --args="--smoke-test"` (or `gradlew.bat run --args="--smoke-test"` on Windows). It closes after 60 rendered frames and prints a completion message after cleanup.

## Controls

- `Tab`: switch between captured gameplay pointer and free editor pointer.
- `W`, `A`, `S`, `D`: walk while the pointer is captured.
- Mouse movement: look around while the pointer is captured.
- `Space`: jump.
- `E`: pick up or drop a gravity enabled object under the crosshair.
- Left mouse button: throw a held object.

In free pointer mode, click an object in the Scene Hierarchy to edit its transform and gravity in the Inspector. Click empty hierarchy space to clear selection.
