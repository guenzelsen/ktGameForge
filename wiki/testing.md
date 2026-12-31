# Testing

```sh
./gradlew test                                  # everything
./gradlew :render-vulkan:test                   # one module
./gradlew test --tests '*AABBTest'              # one class (root project)
```

## Where a test goes

| The test needs … | Put it in |
| --- | --- |
| One module only | `modules/<name>/src/test/kotlin` |
| Several systems or a full simulation | `src/test/kotlin` (root) |

Mirror the production package and name the class after its subject.

## Headless simulation

No window or GPU is needed for game logic. In root tests:

```kotlin
val scene = Scene()
scene.add(GameObject(null))
scene.update(1f / 60f)      // io.github.guenzelsen.ktGameForge.testing.update
```

`scene.player` and `scene.puzzle` give access to the simulated player and puzzle rules.

## Fakes

`modules/test-support` provides `FakeAudioOutput`, `FakeInputState`, `FakeWindow`, `InMemoryTextStore` and
stub graphics resources. Add `testImplementation(project(":test-support"))` to a module that needs them.

## Desktop checks

Automated tests do not cover what you see. For rendering or UI changes also run the smoke tasks and look at
the result yourself. To capture the last frame:

```sh
./gradlew run --args="--smoke-test --screenshot=/tmp/frame.png"
```
