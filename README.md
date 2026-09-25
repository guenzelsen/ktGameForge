# Kotlin graphic engine

The demo uses JDK 25 and a desktop with OpenGL. From the repository root, run:

```sh
./gradlew build
./gradlew run
```

On Windows, use `gradlew.bat build` and `gradlew.bat run`. The Gradle launch task adds the required first-thread JVM option on macOS.

The demo loads its cactus model and skybox images from `src/main/resources`, so launch from the repository root. LWJGL natives are selected for Linux, macOS, and Windows. Linux startup and clean shutdown passed twice; macOS and Windows desktop runs still need verification.

To check startup, rendering, and normal resource cleanup on a desktop, run `./gradlew run --args="--smoke-test"` (or `gradlew.bat run --args="--smoke-test"` on Windows). It closes after 60 rendered frames and prints a completion message after cleanup.

## Controls

- `Tab`: switch between captured gameplay pointer and free editor pointer.
- `W`, `A`, `S`, `D`: walk while the pointer is captured.
- Mouse movement: look around while the pointer is captured.
- `Space`: jump.
- `E`: pick up or drop a gravity enabled object under the crosshair.
- Left mouse button: throw a held object.

In free pointer mode, click an object in the Scene Hierarchy to edit its transform and gravity in the Inspector. Click empty hierarchy space to clear selection.
