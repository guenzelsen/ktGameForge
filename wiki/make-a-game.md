# Make a game

A game is a **project folder**. It holds data only, so you can build levels without writing Kotlin.

!!! note "Your own code"
    A project cannot contain code. For your own behaviors and systems, put the project in a
    [game repository](#your-own-code).

## Project structure

```text
my-game/
  project.json            id, title, level order, asset catalog
  assets/                 imported models, textures, sounds, prefabs
  scenes/
    main.scene.json       the first level
    *.scene.json          more levels
```

| Part | What it is | Who writes it |
| --- | --- | --- |
| `project.json` | Lists the levels in play order and every imported asset with a stable ID | The editor |
| `assets/` | Copies of imported files, so the folder can be moved as a whole | The editor on import |
| `scenes/` | One file per level: objects, components, spawn, objectives, rendering settings | The editor on save |

`samples/linked-rooms` is a complete project. Open it with `./gradlew editSample`.

## 1. Create the project

1. Start the editor with `./gradlew run`.
2. Press **New project**, enter a name and the folder to create it in, and press **Create and open**.
   **Start with** chooses between an empty level and a small example level.

The editor creates the folders and opens the level `scenes/main.scene.json`. The project overview lists the
project from then on. To skip the overview:

```sh
./gradlew run --args="--editor --project=/path/to/my-game"
```

## 2. Build a level

1. In the Scene Hierarchy, press **+ Create** and add a **Floor**. **Cube** and **Ramp** build walls and slopes.
2. Add an **Empty**, then add the `light` component to it in the Inspector.
3. Move, rotate and scale objects with the viewport handles.
4. Set where the player starts in **Viewport → Rendering → Player spawn**.
5. Press **Play** to try it and **Stop** to return to editing. Save with Ctrl+S.

New shapes are solid: they have a mesh, a box collider and a `static` rigid body. The body type decides how an
object takes part in physics:

| Body | Use it for |
| --- | --- |
| `static` | Floors and walls |
| `dynamic` | Things that fall and can be pushed, such as crates |
| `kinematic` | Things moved by a behavior or animation, such as doors and platforms |
| `trigger` | Areas that notice contact but do not block, such as plates and exits |

To make doors, plates and an exit, see [Build puzzles](puzzles.md).

## 3. Add your own assets

In the Assets panel, open **Import asset**, enter the absolute path of the file and press **Import**. OBJ,
glTF/GLB, PNG, JPEG, WAV and Ogg Vorbis files are supported. Select the imported asset to insert or assign it.

To reuse a group of objects, save it as a prefab with **Prefab actions → Save selected prefab**. The path must be
inside the project's `assets/` folder. **Insert linked** then places instances that follow changes to the prefab.

## 4. Add more levels

1. Choose **File → New scene** and build the level. A new scene is empty, so add a floor and a light again.
2. Choose **File → Save scene as...** and save it into the project's `scenes/` folder, for example
   `/path/to/my-game/scenes/tower.scene.json`.
3. Open **File → Project settings...**, pick the scene under **Add level** and order the levels with **Up** and
   **Down**.

The same window sets the **Game title** and turns **Gamepad support** on or off.

## 5. Play, export and package

Play the whole game, with title screen, level order and saved progress:

```sh
./gradlew run --args="--game --project=/path/to/my-game"
```

Save the scene, then open **File → Validate / Export...**. **Validate project** reports missing targets and
assets. **Export playable project** writes the levels and the assets they use to a new folder outside the
project.

To give the game to players who have no JDK, build a package on the platform they use:

```sh
./gradlew packageApp -PgameProject=/path/to/my-game
```

The result is in `build/jpackage/kt-game-forge`. Only the Linux package has been run so far; the repository
`README.md` lists what macOS and Windows still need.
A game with its own code is packaged from [its repository](#your-own-code).

## Your own code

A game with code has its own repository next to the engine checkout:

```text
projects/
  kotlin-graphic-engine/
  my-game/
    settings.gradle.kts     includes the engine and its Gradle plugin
    build.gradle.kts        implementation("io.github.guenzelsen:runtime")
    src/main/kotlin/        Main.kt, behaviors, systems
    game/                   project.json, assets/, scenes/
```

To start one, press **New project** in the project overview and tick **With Kotlin code**. The small example level then
comes with a behavior (`Spinner.kt`) and an input action (`Controls.kt`). `rootProject.name` in
`settings.gradle.kts` names the jar and the packaged app. If you move the game or the engine, change
`engineDirectory` in `gradle.properties`.

The two build files by hand:

```kotlin
// settings.gradle.kts
pluginManagement {
    includeBuild("../kotlin-graphic-engine/build-logic")
}

rootProject.name = "my-game"

includeBuild("../kotlin-graphic-engine")

dependencyResolutionManagement {
    versionCatalogs {
        create("engine") { from(files("../kotlin-graphic-engine/gradle/libs.versions.toml")) }
    }
}
```

```kotlin
// build.gradle.kts
plugins {
    alias(engine.plugins.kotlin.jvm)
    id("io.github.guenzelsen.kt-game-forge")
}

kotlin {
    jvmToolchain(25)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("io.github.guenzelsen:runtime")
}

application {
    mainClass.set("MainKt")
}
```

`Main.kt` starts the engine:

```kotlin
fun main(args: Array<String>) = KtGameForge.run(args)
```

It needs no list of your classes. The build finds them by their annotations, and mistakes such as two behaviors with
one name fail the build:

| Annotation | Marks |
| --- | --- |
| `@GameBehavior("name")`, `@Setting` | A [behavior](add-behavior.md) and its settings |
| `@GameSystem` | A [system](add-system.md), with `after` and `before` if its order matters |
| `@GameInput`, `@Binding` | The game's [input actions](add-input.md) |

Annotations work in one Gradle module of the game. `KtGameForge.run(args) { ... }` still registers things by hand.

The project overview runs the first two for you. Otherwise run them in the game repository: the engine's own editor
rejects behavior names it does not know.

| Command | What it does |
| --- | --- |
| `./gradlew editor` | Opens `game/` in the editor |
| `./gradlew play` | Plays `game/` |
| `./gradlew packageApp` | Builds `build/jpackage/my-game` with the game's code and its own Java runtime |

`-PgameProject=<folder>` uses another project folder, and `--args="..."` adds [arguments](getting-started.md#useful-arguments).
The plugin's settings, if the defaults do not fit:

```kotlin
ktGameForge {
    gameDirectory.set(layout.projectDirectory.dir("game"))
    appName.set("my-game")
}
```
