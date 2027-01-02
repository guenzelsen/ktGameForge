# Getting started

## Requirements

- JDK 25 (the Gradle toolchain uses it)
- A Vulkan-capable desktop
- `glslc`, only if you edit Vulkan shaders

## Build and run

Run Gradle from the repository root. On Windows use `gradlew.bat`.

```sh
./gradlew build      # compile, test, lint, package
./gradlew run        # start the editor with the project overview
```

| Task | What it does |
| --- | --- |
| `editor`, `play` | Opens or plays a project, the sample unless `-PgameProject=<folder>` names one |
| `editSample` | Opens `samples/linked-rooms` in the editor |
| `playSample` | Plays `samples/linked-rooms` as a game |
| `test` | Runs all tests, including the architecture rules |
| `ktlintFormat`, `ktlintCheck` | Formats and checks Kotlin and Gradle scripts |
| `smokeTest`, `editorSmokeTest`, `gameplaySmokeTest` | Bounded runs that exit on their own (need a desktop) |
| `physicsBenchmark`, `editorBenchmark` | Benchmarks without a window |
| `vulkanProbe` | Checks the Vulkan device and renderer |
| `installDist` | Installs a runnable distribution in `build/install` |
| `packageApp` | Builds an app image with its own Java runtime |

`./gradlew tasks --group engine` lists the engine shortcuts. They have fixed arguments; for your own flags
use `run`:

```sh
./gradlew run --args="--project=samples/linked-rooms --game"
```

## Useful arguments

| Argument | Meaning |
| --- | --- |
| `--editor`, `--game` | Mode (default comes from `engine.properties`) |
| `--project=<folder>` | Open a project |
| `--scene=<file>` | Start with a specific scene |
| `--config=<file>` | Override `engine.properties` |
| `--input=<file>` | Override key bindings |
| `--window=1280x720`, `--ui-scale=1.5` | Window and UI size |

## Project overview

Without `--project` or `--scene` the editor starts with the list of your projects.

- **New project** creates a project, with or without [your own code](make-a-game.md#your-own-code), and starts with an
  empty level or a small example.
- **Add existing** lists a project folder or game repository, and **Scan folder** every project below a folder.
- **Open** or a double-click edits the selected project, and **Play** starts it as a game. Projects marked **Kotlin**
  are built first and open in their own window.
- **Remove from list** keeps the files.

**File → Project overview** returns to the list.

## Editor basics

1. Create objects in the Hierarchy, edit them in the Inspector, place assets from the Assets panel.
2. **Play** runs a copy of the scene; **Stop** restores what you edited.
3. **Pause** and **Step** advance one 1/60 s step at a time, which is the easiest way to debug behavior.
4. Hold the right mouse button in the viewport to fly the camera with WASD and Q/E.

The repository `README.md` describes every editor control.
