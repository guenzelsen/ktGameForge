# Rendering and ports

## Backends

**Vulkan is the engine's backend.** OpenGL (`--legacy`) is frozen: it gets bug fixes and must keep
compiling and starting, but new features go to Vulkan only. Give every new method on a graphics port a
default, so OpenGL needs no implementation.

## Adding a rendering feature

1. Put the data in the port: `graphics.port` (for example `RenderSettings`, `Renderable`,
   `RenderMaterial`), with a default.
2. Fill it in `scene/SceneRenderView.kt`.
3. Implement it in `graphics.vulkan`.
4. If users can switch it, report it in `GraphicsCapabilities` so the editor can hide the control.
5. Save it in the scene if needed, see [Add a component or setting](add-component.md).

## Vulkan shaders

Sources are in `modules/runtime/src/main/resources/shaders/vulkan`. The compiled `.spv` files are part of the repository,
so rebuild them after every edit:

```sh
./scripts/compile-vulkan-shaders.sh   # needs glslc
```

A new shader file must also be added to the list in that script.

The editor's **Reload shaders** recompiles `scene.vert` and `scene.frag` while running.

## Replacing a technology

Implement the port and select your adapter in `core.KtGameForge`.

| Port | Existing adapters |
| --- | --- |
| `GraphicsPort`, `GraphicsResourceFactory` | Vulkan, OpenGL |
| `WindowPort` | `VulkanWindow`, `OpenGlWindow` |
| `InputState` | `GlfwInput` |
| `AudioOutput` | `OpenAlAudioOutput` |
| `TextStore` | `FileTextStore` |

For checking Vulkan with validation layers, pass `-PvulkanValidationLayerPath=<folder>` to a run task.
