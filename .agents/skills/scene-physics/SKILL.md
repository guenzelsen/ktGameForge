---
name: scene-physics
description: Implement or debug scene objects, transforms, collisions, gravity, raycasts, and player interaction in this Kotlin engine. Use for behavior under scene, math, physics, or input; skip rendering-only changes.
---

# Scene and Physics

Read the relevant classes in `src/main/kotlin/io/github/guenzelsen/ktGameForge/{scene,math,physics,input}` before changing behavior.

- `Scene.gameObjects` holds roots. `GameObject.addChild` links a child's `Transform.parent`; `Transform.getWorldMatrix()` composes local transforms for rendering. Keep hierarchy and cleanup behavior consistent when adding or removing objects.
- `GameObject.getAABB()` combines mesh bounds across children using position and scale. It currently does not account for rotation. When changing collision or selection, check the intended world bounds, including nested and negative-scale objects; add focused tests for changed math.
- `EngineApplication` runs `PlayerController.update` and then `Scene.update` inside the fixed step. `Scene.update` runs the kinematic pass, builds a `SpatialIndex`, then moves dynamic bodies lowest first. Preserve that order unless the requested behavior requires a deliberate change.
- Movement is swept: `PhysicsSystem.moveAxis` uses `AABB.sweep` to stop at the first blocking surface, and `moveWithSlide()`/`moveVertical()` call it per axis. Dynamic bodies push other dynamic bodies, sleep when resting, and `BodyTypes.KINEMATIC` movers carry and push them. `raycast()` is a linear scan that returns the nearest object by collider bounds.
- Physics reproduction tests live in `PhysicsSystemTest`; drive them through `FixedStepClock` at 30, 60 and 144 Hz.

Run `./gradlew build` after Kotlin changes. Use `src/test/kotlin` for pure math and collision tests; JUnit 5 is configured.
