# Roadmap

The next feature to implement is listed first; planned follow-ups are under [Later](#later). Once it is done, move it to [CHANGELOG.md](CHANGELOG.md). Test results are in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Next feature

### Annotation-based registration

A game marks its classes instead of listing them in `KtGameForge.run`.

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
- [ ] 3. Set up KSP in the Gradle plugin (`build-logic/`), so a game needs no setup of its own.
- [ ] 4. Generate behavior settings from `@Setting` properties, using the behavior setting declarations (`BehaviorSetting`).
- [ ] 5. Add `@GameSystem` with an explicit order, because discovered classes have none and systems in one phase run in registration order.
- [ ] 6. Use it in the game repository template and document it in the wiki.

#### Decisions

- KSP rather than classpath scanning: mistakes fail the build, startup does no scanning and packaged games need no scanning library.
- Behaviors come first, systems second, because only systems depend on order.

#### Done when

A behavior and a system in a game repository work in the editor, game and packaged app with an empty `KtGameForge.run(args)`.

## Later

### Open points from game code in its own repository

Limits accepted for that feature. None is planned in changesets yet.

- **Publishing:** nothing is published. `includeBuild` uses a local engine checkout, so nothing is uploaded.
- **Bundled resources:** all of them are in `runtime`, with one `assets.txt` and nothing to merge. Splitting them by module can follow.
- **Behavior settings:** they cannot refer to objects or assets. That needs ID remapping, missing-target checks and export support.
- **Built-in gameplay:** the puzzle rules, menus and HUD stay built in until a game needs to replace them.
- **API stability:** there is no stable API. A game follows the engine checkout.
- **Other users:** decided on 2026-12-31 that the engine stays for its author only, with no license for now. Revisit when someone else wants to use it; that needs a license and versioned releases.
