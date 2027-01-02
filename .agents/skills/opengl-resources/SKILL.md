---
name: opengl-resources
description: Fix bugs in the frozen OpenGL backend (--legacy) of this Kotlin engine, or keep it compiling and starting after a shared graphics change. Use only for modules/render-opengl and the GLSL files directly under resources/shaders; use vulkan-rendering for new rendering features.
---

# OpenGL Backend (frozen)

OpenGL gets bug fixes only. New rendering features go into Vulkan. When a shared change touches `graphics.port` or `graphics.resource`, give new methods a default so this backend needs no implementation.

The code is in `modules/render-opengl` (package `graphics.opengl`). `OpenGlGraphicsAdapter` implements `GraphicsPort`, and `MasterRenderer` draws the scene.

## Rules

- Create GL objects only after `OpenGlWindow` exists, and release them before it closes. `AssetManager` owns shared meshes, textures and skyboxes; the adapter owns shaders, targets and the shadow map.
- Pair every GL object and native buffer with its cleanup, also when construction fails partway.
- `loadShader(name)` reads `/shaders/<name>` from the classpath; the files are in `modules/runtime/src/main/resources/shaders`. The `vulkan/` folder below it belongs to the other backend.
- Call `ShaderProgram.createUniform` before setting a uniform.
- `Mesh` attributes are 0 position, 1 UV, 2 normal. The normal map is on texture unit 2. Its tangent frame comes from screen-space derivatives, so there is no tangent attribute.
- Restore the GL state a pass changes. The skybox, scene, outline and ImGui passes follow each other in one context.
- Colour textures are sRGB, and decoding is on only while the scene samples them, so ImGui previews show the stored colours. Normal maps are loaded with `srgb = false`.
- Take lights and the shadow matrix from `graphics.SceneLighting`, which both backends share.

## Verify

Run `./gradlew build`, then on a desktop `./gradlew run --args="--legacy --smoke-test"` and `./gradlew run --args="--legacy --editor-smoke-test"`. After a change to shared code, run the same checks without `--legacy`.
