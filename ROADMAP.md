# Roadmap

Only the next feature to implement is listed here. Once it is done, move it to [CHANGELOG.md](CHANGELOG.md). Test results are in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Next feature

### Game code in its own repository

A game lives in its own repository, uses the engine as a dependency and adds its own behaviors and systems.

```text
my-game/
  settings.gradle.kts     includeBuild("../kotlin-graphic-engine")
  build.gradle.kts
  src/main/kotlin/        Main.kt, behaviors, systems
  game/                   project.json, assets/, scenes/
```

```kotlin
fun main(args: Array<String>) = KtGameForge.run(args) {
    behavior("spinner", ::Spinner)
}
```

The editor has to start from the game repository, because scene loading rejects unknown behavior names.

#### Current blockers

- Startup logic is in the root application's `Main`, not in the library.
- `Simulation` registers the gameplay behaviors and builds a fixed list of systems.
- A behavior only has `target`, `travel` and `sound` as settings.
- JVM flags and `packageApp` are set up only in the root build script.

#### Changesets

Each item is one changeset that builds, passes `./gradlew test ktlintCheck`, keeps the sample playable and updates `docs/ARCHITECTURE.md` when it changes the architecture. Work top to bottom. Changesets 1–8 are the first milestone: own code runs in an own repository.

**1. Runtime library**

- [x] 1. Add `modules/runtime` and move `core` and `diagnostics` into it together; the root keeps only `Main`.
- [x] 2. Move `src/main/resources`, the `assets.txt` task and the LWJGL natives (`runtimeOnly`) into `runtime`. Adjust `compile-vulkan-shaders.sh`, `SampleSceneFormatTest` and the editor's default shader directory, which must also work when the editor starts from a game repository.

**2. Entry point**

- [ ] 3. Add a `GameModule` interface for behaviors and systems to `scene`; the built-in gameplay registers through it.
- [ ] 4. Let `Simulation` install the systems a `GameModule` provides, in the editor, game and benchmarks. Systems stay installed across level changes and reset through `scene.onCleanup`.
- [ ] 5. Add `KtGameForge.run(args, …)` to `core`; the root `Main` calls it. Export and benchmarks see the game's behaviors too.

**3. Consume it**

- [ ] 6. Give all modules a group, and let `runtime` expose what a game compiles against as `api`: at least `scene`, `kernel`, `platform-api` and `physics-api`.
- [ ] 7. Build a minimal game repository outside this one: `includeBuild`, JVM flags and an empty `Main`.
- [ ] 8. Add a `Spinner` behavior to it; fix whatever stops it in the editor and game.

**4. Own behavior settings**

- [ ] 9. Let a behavior declare its settings with name, type (number, boolean or text) and default when it registers.
- [ ] 10. Store the settings in `ComponentFile`, with scene loading, saving and validation against the declaration.
- [ ] 11. Support them in prefab overrides, merged per setting.
- [ ] 12. Show the declared settings in the Inspector, including Undo and Redo.

**5. Template and packaging**

- [ ] 13. Add a Gradle plugin for the JVM flags in its own included build (`build-logic/`), and use it in the engine and the game repository.
- [ ] 14. Add the `editor` and `play` tasks to the plugin.
- [ ] 15. Move `packageApp` into the plugin; update the `PLAY.txt` written by export.
- [ ] 16. Turn the game repository into a template and document it in the wiki.

#### Decisions

- No publishing yet. `includeBuild` uses a local engine checkout, so nothing is uploaded.
- All bundled resources move to `runtime` together, so there is one `assets.txt` and nothing to merge. Splitting them by module can follow later.
- Behavior settings cannot refer to objects or assets yet. That would also need ID remapping, missing-target checks and export support.
- The puzzle rules, menus and HUD stay built in until a game needs to replace them.
- No stable API promise. The game follows the engine checkout.
- Assumes a single user. Others using the engine would also need versioned publishing and a license.

#### Done when

A repository outside this one can open the editor, attach `spinner` to a cube, save, play and package the game without any change to the engine.
