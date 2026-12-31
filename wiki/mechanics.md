# Core mechanics

## Ports and adapters

The core depends on interfaces (**ports**). Concrete technology (GLFW, Vulkan, OpenGL, OpenAL, files) sits
behind **adapters** that `core` plugs in.

```mermaid
flowchart LR
    core[core: KtGameForge and EngineApplication] --> systems[Systems]
    core --> adapters[Adapters]
    systems --> ports[Ports]
    adapters -.implement.-> ports
```

## One simulation step

The simulation runs at a fixed 1/60 s. A **system** (`kernel.EngineSystem`) registers steps in a **phase**.
Phases run in this order; steps inside a phase run in registration order.

| Phase | What happens |
| --- | --- |
| `LIFECYCLE` | New components get `onCreate`, removed ones `onDestroy` |
| `PRE_PHYSICS` | Player intent, animation |
| `PHYSICS` | Moving platforms, character, dynamic bodies |
| `CONTACTS` | Overlap events, `onEnter` / `onExit` |
| `GAMEPLAY` | Pressure plates, then puzzle rules |
| `BEHAVIOR` | All other component updates |
| `POST` | Camera follows the player |

`core.Simulation` installs the engine's systems, then those each `GameModule` provides.

## How systems talk

| Channel | Use it for | Example |
| --- | --- | --- |
| `Scene.events` (`EventBus`) | "Something happened" | `scene.events.publish(SoundRequested(...))` |
| `Scene.services` (`ServiceRegistry`) | Asking another system | `scene.services.require<PlayerBody>()` |
| `Scene.onCleanup` | Dropping runtime state when a scene is replaced | reset counters |

Events are synchronous and delivered to subscribers of the **exact** event class.

## Objects and components

A `Scene` holds a tree of `GameObject`s. Each has an ID, a local `Transform` (rotation is Euler XYZ in
degrees), optional mesh and textures, components and children.

A component stores its saved settings in a `ComponentFile` (`config`). Fields you keep on the component
object itself are **runtime state**: they are never saved and are rebuilt on Play, Stop and restart.

| Hook | Called |
| --- | --- |
| `onCreate` | when it joins a running scene |
| `onUpdate` | once per step, in `updatePhase` (only `BEHAVIOR` or `GAMEPLAY`) |
| `onEnter`, `onExit` | when the owner starts or stops overlapping another object |
| `onDestroy` | when it leaves, or the scene is cleaned up |

Edit mode does not run the simulation, so hooks only fire during Play.

## One frame

```mermaid
flowchart LR
    A[time and ImGui frame] --> B[editor or game UI]
    B --> C[fixed simulation steps, at most 5]
    C --> D[draw view and HUD]
    D --> E[present and poll events]
```

Renderers never see the `Scene`. `SceneRenderView` turns it into a read-only `RenderScene` once per frame.
