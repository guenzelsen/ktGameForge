# Add a system or module

Add a system when a feature has its own per-step logic over the whole scene. For one object, use a
[behavior](add-behavior.md) instead.

The example counts overlaps. It has two modules: `score-api` (what others may use) and `score`
(the implementation).

## 1. Create the modules

In `settings.gradle.kts` add `"score-api"` and `"score"` to `engineModules`. In
`modules/runtime/build.gradle.kts` add both to the list of `implementation(project(...))` dependencies. Add them to the
root `testImplementation` list too if root tests use them.

`modules/score-api/build.gradle.kts`:

```kotlin
// Score contract.
```

`modules/score/build.gradle.kts`:

```kotlin
dependencies {
    api(project(":score-api"))
    api(project(":scene"))
}
```

Kotlin, JUnit and ktlint are configured for every module by the root build.

## 2. Write the contract

`modules/score-api/src/main/kotlin/io/github/guenzelsen/ktGameForge/score/api/ScoreStatus.kt`:

```kotlin
package io.github.guenzelsen.ktGameForge.score.api

/** What other systems may know about the score. */
interface ScoreStatus {
    /** Number of overlaps that have begun since the scene started. */
    val touches: Int
}
```

## 3. Write the system

`modules/score/src/main/kotlin/io/github/guenzelsen/ktGameForge/score/ScoreSystem.kt`:

```kotlin
package io.github.guenzelsen.ktGameForge.score

import io.github.guenzelsen.ktGameForge.kernel.EngineSystem
import io.github.guenzelsen.ktGameForge.kernel.Phase
import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.scene.OverlapEvent
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.score.api.ScoreStatus

/** Counts the overlaps that begin in a scene. */
class ScoreSystem(
    private val scene: Scene,
) : EngineSystem,
    ScoreStatus {
    private var pending = 0

    override var touches = 0
        private set

    override fun install(scheduler: SystemScheduler) {
        scene.services.register<ScoreStatus>(this)
        scene.events.subscribe<OverlapEvent.Began> { pending++ }
        scheduler.on(Phase.GAMEPLAY) { _ ->
            touches += pending
            pending = 0
        }
        scene.onCleanup {
            pending = 0
            touches = 0
        }
    }
}
```

## 4. Wire it up

In `GameplayModule`:

```kotlin
override fun systems(scene: Scene) = listOf(PuzzleSystem(scene), ScoreSystem(scene))
```

A game outside the engine uses `KtGameForge.run(args) { system(::ScoreSystem) }` instead.

A system that needs input or the camera is installed by the application instead, like
`PlayerControlSystem` in `EngineApplication`.

Other systems now use `scene.services.require<ScoreStatus>()` and depend only on `:score-api`.

## 5. Tell the architecture test

In `ArchitectureTest`, add to `ALLOWED`:

```kotlin
"score.api" to listOf(),
"score" to listOf("score.api", "kernel", "scene"),
```

## 6. Test it

`modules/score/src/test/kotlin/io/github/guenzelsen/ktGameForge/score/ScoreSystemTest.kt`:

```kotlin
package io.github.guenzelsen.ktGameForge.score

import io.github.guenzelsen.ktGameForge.kernel.SystemScheduler
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.OverlapEvent
import io.github.guenzelsen.ktGameForge.scene.Scene
import kotlin.test.Test
import kotlin.test.assertEquals

class ScoreSystemTest {
    @Test
    fun `counts overlaps in the gameplay phase`() {
        val scene = Scene()
        val score = ScoreSystem(scene)
        val scheduler = SystemScheduler().also { it.install(score) }

        scene.events.publish(OverlapEvent.Began(GameObject(null), GameObject(null)))
        scheduler.step(0f)

        assertEquals(1, score.touches)
    }
}
```

## 7. Document it

Update `docs/ARCHITECTURE.md`: the package table, the module table and the runtime description.
