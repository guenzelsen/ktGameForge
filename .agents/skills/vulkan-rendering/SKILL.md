---
name: vulkan-rendering
description: Implement or debug rendering in this Kotlin engine, including Vulkan shaders, pipelines, GPU resources, swapchain, shadows, anti-aliasing, and the ImGui renderer. Use for any new rendering feature and for work in modules/render-vulkan or graphics-api; use opengl-resources only for bugs in the legacy backend.
---

# Vulkan Rendering

Vulkan is the default backend and the only one that gets new features. OpenGL (`--legacy`) is frozen, so do not port features to it.

Read the Vulkan paragraphs under "Runtime structure" in `docs/ARCHITECTURE.md` first, plus "Texture filtering, anti-aliasing and transparency" when it applies. The code is in `modules/render-vulkan` (package `graphics.vulkan`).

## Boundaries

- Renderers draw a `RenderScene` and never import `scene`. To pass new data, extend `graphics.port`, fill it in `scene.SceneRenderView`, and convert it in `VulkanSceneDraws`.
- Give new `GraphicsPort` or `GraphicsResourceFactory` methods a default, so OpenGL still compiles.
- Keep scene and project files free of backend handles.

## Shaders

- Sources are in `modules/runtime/src/main/resources/shaders/vulkan`. After editing one, run `scripts/compile-vulkan-shaders.sh` (needs `glslc`) and commit the `.spv` files too. Gradle does not compile them, so an old `.spv` file fails silently. Add new shaders to the list in the script.
- Shader reload in the editor recompiles only `scene.vert` and `scene.frag`.
- The std140 `Frame` block is set 0, binding 0, and is declared in several shaders. Change the offsets in `VulkanFrameUniforms`, every shader that declares the changed part, and `VulkanFrameUniformsTest` together. Append new fields at the end.
- Set 0, binding 1 is the shadow map, set 1 the material texture or skybox, and set 2 the normal map. Push constants carry the model matrix and material values; their size is `PUSH_CONSTANT_BYTES` in `VulkanScenePipeline`.

## Lifetime

- Two frames are in flight. Hand replaced GPU objects to `VulkanDeferredReleases` instead of destroying them. Rewrite per-slot data only while recording that slot.
- Build the replacement first and retire the old object afterwards, so a failure keeps the working one.
- `AssetManager` owns shared meshes, textures and skyboxes. The adapter owns pipelines, targets, descriptors and device objects, and releases them also after a partial start.
- Defer swapchain recreation while the framebuffer has size zero.
- Retire a GUI image's descriptor together with its image.

## Colour

Shading is linear. Colour textures and the scene target are sRGB formats, so the hardware encodes once. Normal maps are UNORM. `imgui.frag` handles both sRGB and UNORM swapchains through a specialization constant.

## Verify

1. Run `./gradlew build`.
2. On a desktop, run `./gradlew smokeTest editorSmokeTest`, and `./gradlew vulkanProbe` after device or swapchain changes.
3. Check for validation errors. If the validation layer is not found, pass `-PvulkanValidationLayerPath=<directory of the layer manifest>`.
4. Look at the result with `./gradlew editSample`, or save an image from a smoke run with `./gradlew run --args="--smoke-test --screenshot=<file>"`.

Update `docs/VERIFICATION.md` with what you measured, and `docs/ARCHITECTURE.md` when frame flow or resource ownership changes.
