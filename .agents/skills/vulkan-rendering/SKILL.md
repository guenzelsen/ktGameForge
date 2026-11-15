---
name: vulkan-rendering
description: Implement or debug Vulkan windowing, rendering, GPU resources, shaders, and ImGui integration in this Kotlin engine. Use for Vulkan backend work; use the OpenGL skill only when changing OpenGL code.
---

# Vulkan Rendering

Read the Vulkan sections of `docs/ARCHITECTURE.md` and the feature matrix in `docs/VERIFICATION.md` before changing backend boundaries. Check actual interfaces under `core.port`, `gui.GuiBackend`, and the application frame loop; do not assume the existing OpenGL frame lifecycle maps directly to Vulkan.

- Vulkan is the default for editor and game; OpenGL is used only with `--legacy` (no automatic fallback). Keep both backends at feature parity through `graphics.SceneLighting` and matching shaders. A Vulkan window must use `GLFW_NO_API`; report loader, surface, device, queue, and swapchain failures with actionable messages. Do not create an OpenGL context in Vulkan mode.
- Own instance, debug messenger, surface, device, queues, swapchain, command pools, synchronization objects, images, buffers, descriptors, and pipelines in the Vulkan adapter. Release them in dependency order, including after partial initialization. Wait for submitted work before replacing or freeing referenced resources.
- Treat framebuffer size, acquire/submit/present, image layouts, and offscreen-to-sampled transitions explicitly. Handle zero-sized windows by deferring swapchain recreation until the framebuffer is nonzero.
- Build SPIR-V reproducibly from shader sources with `scripts/compile-vulkan-shaders.sh` and package compiled shaders as classpath resources; runtime shader reload compiles only the scene pair with shaderc. Runtime and installed distributions must not require a shader compiler or repository working directory.
- Verify the exact imgui-java binding before choosing an ImGui renderer. Its GLFW platform adapter may be reused only with compatible callback ownership; its OpenGL renderer must not run in Vulkan mode. Confirm font upload, clipping, input, and sampled viewport images on a desktop.
- Keep scene and project serialization independent of backend handles. Register GUI images through backend-owned descriptors and retire them when the related texture or viewport is replaced. Preserve texture color space and a consistent viewport image orientation.
- Record validation output, GPU/driver, resize and shutdown results, and unsupported features in `docs/VERIFICATION.md`. Update `docs/ARCHITECTURE.md` in the same change whenever frame flow or resource ownership changes. Run `./gradlew build` and relevant desktop smoke checks when the environment permits.
