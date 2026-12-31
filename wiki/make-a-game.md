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
2. Choose **File → New project...**, enter a new folder and press **Create project**.

The editor creates the folders and opens the empty level `scenes/main.scene.json`. To open the project later:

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

## Your own code

A game with code has its own repository next to the engine checkout:

```text
my-game/
  settings.gradle.kts     includeBuild("../kotlin-graphic-engine")
  build.gradle.kts        implementation("io.github.guenzelsen:runtime")
  src/main/kotlin/        Main.kt, behaviors, systems
  game/                   project.json, assets/, scenes/
```

`Main.kt` registers what the game adds:

```kotlin
fun main(args: Array<String>) =
    KtGameForge.run(args) {
        behavior("spinner", ::Spinner, BehaviorSetting.number("speed", 90f))
    }
```

The build needs the JVM flag `--enable-native-access=ALL-UNNAMED` (and `-XstartOnFirstThread` on macOS) in
`applicationDefaultJvmArgs`. Start the editor from this repository, because scene loading rejects unknown
behavior names:

```sh
./gradlew run --args="--editor --project=game"
```

`./gradlew packageApp` in the engine does not include the game's code yet.
