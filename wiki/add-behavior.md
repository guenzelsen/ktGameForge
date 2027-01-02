# Add a behavior

A behavior is the quickest way to make an object do something. This example turns an object.

!!! tip "In a game repository"
    Mark the class with `@GameBehavior("spinner")` and it is registered. Skip steps 1 and 3, and declare
    [settings](#settings) with `@Setting`. The steps below add a built-in behavior to the engine itself.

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

`KtGameForge.run` registers the module before a scene loads.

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
| React to a key or button | [Add an input action](add-input.md) |
| Find the player | `scene.services.require<PlayerBody>()` |
| React to touching | Override `onEnter` / `onExit`; the objects need colliders |
| Read the target picked in the Inspector | `scene.find(config.target)` |
| Run before the puzzle rules | `override val updatePhase = Phase.GAMEPLAY` |

## Settings

A setting is a value each object can choose in the Inspector. In a game repository, mark a property:

```kotlin
@GameBehavior("spinner")
class Spinner(
    config: ComponentFile,
) : Behavior(config) {
    @Setting
    var speed = 90f
}
```

- The property is a `var` of type `Float`, `Boolean` or `String`. Its initial value is the default.
- The object's value is set after construction, so read it in `onCreate` or later, not in an initializer.
- The constructor also runs once without an object, to find the defaults. It must not need `config.target` or have side
  effects; otherwise the game stops at startup and names the behavior. Use `onCreate` for that.
- Settings of an open base class count for every behavior that extends it, also when a behavior overrides the property.
- The property and its setter are public or `internal`. In a base class from another Gradle module they must be public.
- Scenes store the value under the property's name. To rename the property, keep the old name with
  `@Setting("speed")`.

Scenes store only values that differ from the default. A scene that stores a setting the behavior no longer
declares does not load. Settings cannot refer to objects or assets; use `target` for one object.

Without annotations, declare settings when registering and read them with `number("speed")`, `boolean(...)` or
`text(...)`:

```kotlin
KtGameForge.run(args) { behavior("spinner", ::Spinner, BehaviorSetting.number("speed", 90f)) }
```

Built-in behaviors declare them in `GameplayModule.behaviorSettings`.

`Exit.kt`, `Door.kt` and `PressurePlate.kt` are good examples to read.
