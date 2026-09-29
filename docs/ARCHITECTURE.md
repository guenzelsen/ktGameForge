# Architecture

This document describes the current single-module Kotlin/JVM engine. Production code lives under `src/main/kotlin/com/kotlin/game/engine`; bundled scenes and assets live under `src/main/resources`. `core/Main.kt` is the desktop entry point.

## Runtime structure

```mermaid
flowchart TD
    Main[Main: desktop composition] --> App[EngineApplication: frame loop]
    Main --> GL[OpenGL window, graphics and ImGui adapters]
    App --> Editor[GUI: editor session, panels and viewport]
    App --> Input[Input and player controllers]
    App --> Scene[Scene: object hierarchy and components]
    App --> Graphics[GraphicsPort]
    Editor --> Scene
    Input --> Scene
    Scene --> Physics[PhysicsSystem and BroadPhase]
    Scene --> Assets[AssetManager]
    Assets --> Source[AssetSource and Project catalog]
    Assets --> Factory[GraphicsResourceFactory]
    Graphics --> GL
    Factory --> GL
    Editor --> Graphics
```

`Main` creates the GLFW/OpenGL window, ImGui backend, input, and OpenGL graphics adapter. It passes them to `EngineApplication`. The application owns the active scene, cameras, asset manager, audio player, controllers, and fixed-step clock. The graphics API boundary is in `core.port`: `WindowPort`, `GraphicsPort`, `GraphicsResourceFactory`, `ViewportSurface`, and the mesh, texture, and skybox resource interfaces. `graphics.opengl` supplies the current implementations. `GuiBackend` is the corresponding boundary for ImGui submission.

| Package | Responsibility |
| --- | --- |
| `core`, `core.port` | Startup settings, composition, frame timing, application loop, backend contracts, smoke checks, and physics benchmark. |
| `scene` | Scene graph, components and behaviors, settings, project/catalog persistence, asset resolution and GPU cache, prefab handling, and scene serialization. |
| `physics`, `math` | Bounds, broad-phase overlap checks, collision and raycast operations, and hierarchical transforms. |
| `input` | GLFW input state, configurable gameplay bindings, camera/player movement, and object interaction. |
| `graphics`, `graphics.opengl` | Camera and CPU mesh data; OpenGL rendering, shaders, buffers, textures, framebuffer targets, and diagnostics. |
| `gui` | ImGui lifecycle, editor panels and inspector, viewport tools, edit history, play state, and gameplay HUD. |
| `io`, `data`, `audio` | Assimp model loading, built-in geometry, and WAV playback. |

## Startup and frame flow

`LaunchSettings` reads bundled `engine.properties`, optional external configuration, and command-line overrides for mode, project, scene, and input. `--project` opens a portable `project.json` and loads its startup scene, unless `--scene` selects another scene. Without a project, `EngineApplication` reads an external scene or a bundled classpath scene. `ScenePersistence` and `AssetManager` construct runtime objects and resources. Editor mode creates an offscreen viewport; game mode renders directly to the window.

Each frame updates time and the ImGui frame, draws editor controls and its viewport when enabled, advances gameplay, draws the game view and HUD when appropriate, submits ImGui, then updates input and swaps/polls the window. Edit mode does not advance the scene simulation. Play mode uses `FixedStepClock` at 1/60 second with at most five catch-up steps per frame. Paused mode advances only when Step is requested.

`Scene.update` starts newly present components and destroys removed ones, advances dynamic objects through `PhysicsSystem`, computes overlap transitions with `BroadPhase`, sends enter/exit hooks, then runs component update hooks. Built-in behavior types include pressure plate, door, and exit; additional Kotlin behaviors register through `Components` before a scene loads. The scene also tracks player position, puzzle state, physics timing, and collision candidate counts.

## Scene data and editor state

`Scene` owns root `GameObject`s. Each object has a UUID, local `Transform`, optional mesh and texture handles, serialized asset references, components, and children. Parent transforms produce world matrices. Components carry a `ComponentFile` configuration; built-in types include mesh renderer, collider, rigid body, light, interactable, and behavior. Runtime fields such as velocity and contact state remain on scene objects or components.

`SceneFile`, `ObjectFile`, `GeometryFile`, and `ComponentFile` are the JSON scene model. `SceneFiles` reads, writes, and validates versioned scene documents and asset references. Scene and project documents use `AtomicFiles` to write a sibling temporary file before replacing the destination atomically. Bundled assets retain legacy classpath paths; project assets use `asset:<UUID>` references in the same fields, so old scene files remain readable. Project models also save a mesh name beside the legacy index. `ProjectFile` maps IDs to project-relative source paths and import settings; display-name changes leave IDs intact. `ScenePersistence` captures a runtime scene as data or builds objects from that data; it also migrates version 1 content during load. The older `useGravity` JSON field is read for component migration; at runtime, gravity belongs to the `RigidBody` component. Prefabs use a single-root scene document. Instantiation assigns fresh IDs and remaps internal behavior targets.

`EditorUi` draws hierarchy and inspector controls; `EditorDocuments` owns scene/project file actions, and `AssetBrowserPanel` owns the project asset workflow. The Assets panel exposes bundled items and searchable project folders, imported model wireframe and texture previews, insertion, texture assignment, display-name changes, and explicit reimport. `EditorViewport` renders the scene into a `ViewportSurface` and handles selection, camera movement, gizmos, and overlays. `EditorSession` tracks active and multiple selection, Edit/Play/Paused state, explicit committed revisions, dirty state, and up to 100 undo snapshots. Group transforms use the average world position of selected roots as their pivot; a shared world matrix delta is decomposed into each object’s local transform. Preserve-world reparenting rejects singular matrices and transforms that require shear. Completed gestures create one snapshot entry. Play starts from a captured edit snapshot; Stop restores it. Undo, redo, and scene replacement rebuild the runtime scene through `ScenePersistence`, while shared assets remain cached. `SceneRecovery` writes a sidecar snapshot after committed unsaved edits and offers it on reopen without changing the saved scene. Untitled edits use a sidecar under the user state directory. `EditorPreferences` stores camera and recent projects under the user home directory; ImGui layout uses a separate ini file there. Window close is intercepted to ask about unsaved edits.

## Rendering and resource ownership

`ProjectFiles` reads/writes `project.json`; `Project` copies OBJ, MTL and diffuse texture sources into UUID-based folders under `assets/`, so same-name imports do not collide. `ModelDependencies` checks those local dependencies before import/reimport. `AssetSource` resolves project IDs or classpath paths, extracts bundled files when needed, and loads CPU model data. `AssetManager` uploads through `GraphicsResourceFactory`, caches meshes, textures and skyboxes, and closes shared GPU resources. Explicit reimport prepares data and resources before swapping references in the active scene; a failed preparation retains the previous resources. Missing or ambiguous mesh identities block model replacement. Scene objects refer to resources but do not own them. `graphics.opengl` owns the OpenGL implementations; `MasterRenderer` draws a directional shadow pass when enabled, the skybox, visible scene meshes, and editor selection outlines. It handles lights, frustum culling, shader reloads, and draw statistics. The editor viewport owns its offscreen framebuffer target.

Shutdown closes audio, the editor viewport, and scene behavior state first; then the asset manager releases shared GPU resources. The graphics adapter and ImGui backend close before the window destroys the OpenGL context. Keep this order when adding GPU resources.

## Assets and verification

`src/main/resources` contains scene and prefab JSON, OBJ/MTL models, textures, shaders, WAV audio, and default engine properties. Gradle generates an asset catalog from these resources for the editor and bundles them into the application distribution. Tests under `src/test/kotlin` cover timing, transforms, physics/bounds, scene persistence and behavior, assets, and editor session logic. Desktop smoke modes in `core` exercise rendering, editor operations, gameplay, and resource cleanup; `--physics-benchmark` and `--editor-benchmark` run without a window. See `README.md` and `docs/VERIFICATION.md` for run commands and measured checks.
