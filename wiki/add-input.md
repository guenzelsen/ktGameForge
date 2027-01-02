# Add an input action

A game declares its own actions in one enum. Players can rebind them under **Settings**.

```kotlin
import io.github.guenzelsen.ktGameForge.input.api.Binding
import io.github.guenzelsen.ktGameForge.input.api.GameInput
import io.github.guenzelsen.ktGameForge.input.api.GamepadButton
import io.github.guenzelsen.ktGameForge.input.api.Key
import io.github.guenzelsen.ktGameForge.input.api.MouseButton

@GameInput
enum class Controls {
    @Binding("Boost", key = Key.F, gamepad = GamepadButton.Y)
    BOOST,

    @Binding("Aim", mouse = MouseButton.RIGHT)
    AIM,
}
```

Each entry has a label and either a key or a mouse button. The gamepad button is optional and cannot be rebound.
Escape, Tab and the gamepad's Start button belong to the engine.

## Read it

Behaviors and systems use `scene.actions` during a simulation step:

```kotlin
override fun onUpdate(owner: GameObject, scene: Scene, dt: Float) {
    if (scene.actions.justPressed(Controls.BOOST)) owner.velocity.y = 8f
}
```

| Call | Meaning |
| --- | --- |
| `isDown(action)` | The action is held |
| `justPressed(action)` | It was pressed since the previous step; true for one step per press |
| `label(action)` | What the player presses, for prompts, such as `F / Y` |

- Nothing is down in menus, in the editor outside Play, or while the cursor is free. A key held since before then
  counts only after it is released.
- The built-in actions use W, A, S, D, Space, E and the left mouse button, and A, X, RB and RT on a gamepad. Sharing
  one is allowed: both actions happen, and the settings menu marks shared keys.

## Names

Saved bindings use `<game>/<Enum>.<ENTRY>`, for example `my-game/Controls.BOOST`, where the game is the Gradle project
name (`my-game-app` when the code is in a subproject `app`). Spaces become `-`, so `My Game` is
`My-Game`. Renaming any part resets what players chose. The same name works in an `--input` file:
`my-game/Controls.BOOST=71`.

## Without annotations

```kotlin
KtGameForge.run(args) {
    inputAction(Controls.BOOST, InputActionDeclaration.key("my-game/boost", "Boost", Key.F, GamepadButton.Y))
}
```
