---
name: scene-physics
description: Implement or debug scene objects, transforms, components, collisions, gravity, raycasts, the character controller, and player interaction in this Kotlin engine. Use for behavior in modules/scene, math, physics, physics-api, controls, or gameplay; skip rendering-only changes.
---

# Scene and Physics

Read "Startup and frame flow" in `docs/ARCHITECTURE.md` first, including its character controller and physics decision sections. For a new system, follow "Adding a system" there.

## Where things go

- `modules/scene`: `Scene`, `GameObject`, components and their lifecycle. `Scene` holds no simulation logic.
- `modules/physics`: `PhysicsWorld` (the system), `PhysicsSolver` (sweeps), `CharacterController` (the player's body). Other systems use only `CollisionQueries` and `PlayerBody` from `physics.api`, found through `Scene.services`.
- `modules/controls`: `PlayerController` only turns input into a `MoveIntent`. `modules/gameplay`: plates, doors, checkpoints, exits.

## Step order

`Simulation.step` runs the phases of `kernel.Phase` in order; within a phase, steps run in registration order. Inside `PHYSICS`, `PhysicsWorld` moves kinematic bodies, then the character, then dynamic bodies from the lowest up so stacks resolve. Keep this order unless the task needs a different one.

Steps are fixed at 1/60 second. Read a press through `Scene.actions`, so that it reaches exactly one step.

## Rules

- `Scene.gameObjects` holds only the roots; `Scene.objects()` also returns descendants. Attach children with `addChild`, which sets the parent transform and rejects cycles.
- Collisions use `colliderBounds()`, from the `Collider` component. `ownBounds()` and `getAABB()` use the mesh, and `getAABB()` includes children. They all return world-space boxes that enclose the rotated shape, so rotated box colliders are larger than they look. Only ramps collide with their real slope.
- Move bodies with the swept functions (`moveAxis`, `moveWithSlide`, `moveVertical`), or fast bodies tunnel through walls.
- Move the player with `PlayerBody.teleport`, which resets its motion.
- A sleeping body wakes by itself when it gets a velocity, is moved, or loses its support. Any other change that should restart it needs `GameObject.wake()`.
- Velocity, contacts, sleep and animation time are runtime state: never serialize them, and drop what a system keeps for a scene in `Scene.onCleanup`.
- Kinematic bodies carry by world translation only, not rotation or scale.
- There is no rotation from physics, no friction and no restitution.
- Scene files have no backward compatibility. When a format changes, convert the shipped files in `modules/runtime/src/main/resources` and `samples`.

## Verify

Geometry tests go in `modules/physics` or `modules/math`. Tests that run a scene go in the root `src/test/kotlin`, where `Scene.simulation` (package `testing`) drives the same `Simulation` as the application. Add reproductions of movement bugs to `PhysicsSystemTest`, which runs them through `FixedStepClock` at 30, 60 and 144 Hz.

Run `./gradlew test`. After gameplay changes, also run `./gradlew gameplaySmokeTest` on a desktop. `./gradlew physicsBenchmark` measures step time; compare it with `docs/VERIFICATION.md`.
