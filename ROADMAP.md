# Roadmap

The next feature to implement is listed first; planned follow-ups are under [Later](#later). Once it is done, move it to [CHANGELOG.md](CHANGELOG.md). Test results are in [docs/VERIFICATION.md](docs/VERIFICATION.md).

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

- A behavior only has `target`, `travel` and `sound` as settings.
- JVM flags and `packageApp` are set up only in the root build script.

#### Changesets

Each item is one changeset that builds, passes `./gradlew test ktlintCheck`, keeps the sample playable and updates `docs/ARCHITECTURE.md` when it changes the architecture. Work top to bottom. Changesets 1–8 are the first milestone: own code runs in an own repository.

**1. Runtime library**

- [x] 1. Add `modules/runtime` and move `core` and `diagnostics` into it together; the root keeps only `Main`.
- [x] 2. Move `src/main/resources`, the `assets.txt` task and the LWJGL natives (`runtimeOnly`) into `runtime`. Adjust `compile-vulkan-shaders.sh`, `SampleSceneFormatTest` and the editor's default shader directory, which must also work when the editor starts from a game repository.

**2. Entry point**

- [x] 3. Add a `GameModule` interface for behaviors and systems to `scene`; the built-in gameplay registers through it.
- [x] 4. Let `Simulation` install the systems a `GameModule` provides, in the editor, game and benchmarks. Systems stay installed across level changes and reset through `scene.onCleanup`.
- [x] 5. Add `KtGameForge.run(args, …)` to `core`; the root `Main` calls it. Export and benchmarks see the game's behaviors too.

**3. Consume it**

- [ ] 6. Give all modules a group, and let `runtime` expose what a game compiles against as `api`: at least `scene`, `kernel`, `platform-api` and `physics-api`.
- [ ] 7. Build a minimal game repository outside this one: `includeBuild`, JVM flags and an empty `Main`.
- [ ] 8. Add a `Spinner` behavior to it; fix whatever stops it in the editor and game.

**4. Own behavior settings**

- [ ] 9. Let a behavior declare its settings with name, type (number, boolean or text) and default when it registers. Keep the declaration plain data, so [annotations](#annotation-based-registration) can generate it later.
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

## Later

### Annotation-based registration

A game marks its classes instead of listing them in `KtGameForge.run`. Starts after the next feature is done.

```kotlin
@GameBehavior("spinner")
class Spinner(config: ComponentFile) : Behavior(config) {
    @Setting var speed = 90f
}

fun main(args: Array<String>) = KtGameForge.run(args)
```

KSP (Kotlin Symbol Processing) generates a `GameModule` from the annotations during the build. Registering by hand keeps working.

#### Changesets

- [ ] 1. Add the annotations and a KSP processor that generates the behaviors of a `GameModule` from `@GameBehavior`. Duplicate and built-in names fail the build.
- [ ] 2. Let `KtGameForge.run` find the generated module in the editor, game, export and benchmarks, including packaged games.
- [ ] 3. Set up KSP in the Gradle plugin from changeset 13, so a game needs no setup of its own.
- [ ] 4. Generate behavior settings from `@Setting` properties, using the declaration from changeset 9.
- [ ] 5. Add `@GameSystem` with an explicit order, because discovered classes have none and systems in one phase run in registration order.
- [ ] 6. Use it in the game repository template and document it in the wiki.

#### Decisions

- KSP rather than classpath scanning: mistakes fail the build, startup does no scanning and packaged games need no scanning library.
- Behaviors come first, systems second, because only systems depend on order.

#### Done when

A behavior and a system in a game repository work in the editor, game and packaged app with an empty `KtGameForge.run(args)`.
