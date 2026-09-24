---
name: scene-physics
description: Implement or debug scene objects, transforms, collisions, gravity, raycasts, and player interaction in this Kotlin engine. Use for behavior under scene, math, physics, or input; skip rendering-only changes.
---

# Scene and Physics

Read the relevant classes in `src/main/kotlin/com/kotlin/game/engine/{scene,math,physics,input}` before changing behavior.

- `Scene.gameObjects` holds roots. `GameObject.addChild` links a child's `Transform.parent`; `Transform.getWorldMatrix()` composes local transforms for rendering. Keep hierarchy and cleanup behavior consistent when adding or removing objects.
- `GameObject.getAABB()` combines mesh bounds across children using position and scale. It currently does not account for rotation. When changing collision or selection, check the intended world bounds, including nested and negative-scale objects; add focused tests for changed math.
- `Main.kt` updates `PlayerController` before `Scene.update()`. Scene physics runs on roots, then object updates recurse through children. Preserve that timing unless the requested behavior requires a deliberate change.
- `PhysicsSystem.moveWithSlide()` and `moveVertical()` use a temporary box with center/eye-height assumptions. Check those assumptions when adjusting player or object movement. `raycast()` currently returns the nearest root object whose combined AABB is hit.

Run `./gradlew build` after Kotlin changes. Use `src/test/kotlin` for pure math and collision tests; the project has no test dependency yet, so add one if tests are introduced.
