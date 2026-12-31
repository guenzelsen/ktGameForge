# Add a behavior

A behavior is the quickest way to make an object do something. This example turns an object.

## 1. Name it

In `modules/scene/src/main/kotlin/io/github/guenzelsen/ktGameForge/scene/BehaviorTypes.kt`:

```kotlin
const val SPINNER = "spinner"
```

This string is stored in scene files, so do not rename it later without converting them.

## 2. Write it

`modules/gameplay/src/main/kotlin/io/github/guenzelsen/ktGameForge/gameplay/Spinner.kt`:

```kotlin
package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Behavior
import io.github.guenzelsen.ktGameForge.scene.Scene

/** Turns its object around the vertical axis while the simulation runs. */
class Spinner(
    config: ComponentFile,
) : Behavior(config) {
    private companion object {
        const val DEGREES_PER_SECOND = 90f
        const val FULL_TURN_DEGREES = 360f
    }

    override fun onUpdate(
        owner: GameObject,
        scene: Scene,
        dt: Float,
    ) {
        val rotation = owner.transform.rotation
        rotation.y = (rotation.y + DEGREES_PER_SECOND * dt) % FULL_TURN_DEGREES
    }
}
```

## 3. Register it

Add it to `GameplayModule.behaviors`:

```kotlin
BehaviorTypes.SPINNER to ::Spinner,
```

`KtGameForge.run` registers the module before a scene loads. A game outside the engine adds its behaviors in the
block instead: `KtGameForge.run(args) { behavior("spinner", ::Spinner) }`.

## 4. Use it

Run `./gradlew editSample`, select an object, add the `behavior` component, choose `spinner` in the
**Behavior** list and press **Play**.

## 5. Test it

`src/test/kotlin/io/github/guenzelsen/ktGameForge/gameplay/SpinnerTest.kt` (the root project, because it needs the
whole simulation):

```kotlin
package io.github.guenzelsen.ktGameForge.gameplay

import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.testing.update
import kotlin.test.Test
import kotlin.test.assertEquals

class SpinnerTest {
    @Test
    fun `spinner turns its object`() {
        val scene = Scene()
        val box = GameObject(null)
        box.setComponents(listOf(ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.SPINNER)))
        scene.add(box)

        scene.update(0.5f)

        assertEquals(45f, box.transform.rotation.y)
    }
}
```

```sh
./gradlew ktlintFormat test ktlintCheck
```

## Common needs

| Need | How |
| --- | --- |
| Play a sound | `scene.events.publish(SoundRequested(SoundRequest("audio/door.wav")))` |
| Find the player | `scene.services.require<PlayerBody>()` |
| React to touching | Override `onEnter` / `onExit`; the objects need colliders |
| Read the target picked in the Inspector | `scene.find(config.target)` |
| Run before the puzzle rules | `override val updatePhase = Phase.GAMEPLAY` |

A behavior can only use settings that already exist on the behavior component (`target`, `travel`,
`sound`). For a new one, see [Add a component or setting](add-component.md).

`Exit.kt`, `Door.kt` and `PressurePlate.kt` are good examples to read.
