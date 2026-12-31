---
name: opengl-resources
description: Add or change shaders, meshes, textures, models, and OpenGL rendering in this Kotlin engine. Use for graphics code or files under modules/runtime/src/main/resources; skip scene-only behavior.
---

# OpenGL Resources

Trace changes through `Window`, `MasterRenderer`, `Mesh`, `ShaderProgram`, `Texture`, and the affected asset before editing.

- `Window` creates the OpenGL context and capabilities. Construct GL-backed objects only after the window exists, and release owned GPU objects during shutdown. Keep any newly allocated native buffers paired with their cleanup.
- `loadShader()` reads `/shaders/<name>` from the classpath. Put shader files in `modules/runtime/src/main/resources/shaders`; register uniforms with `ShaderProgram.createUniform()` before setting them. Check vertex attributes against the `Mesh` layout: position 0, UV 1, normal 2.
- OBJ models are loaded by `ModelLoader` with Assimp; textures use STB image loading. Existing model and texture paths in `Main.kt` are relative to the repository root, so preserve or deliberately update path handling when adding assets.
- `MasterRenderer` draws the skybox before scene objects and restores depth and cull state afterward. Restore any GL state changed by a new pass so later passes render correctly.

Run `./gradlew build` for code changes and inspect visual output in a desktop OpenGL environment when available. The Gradle file currently declares Windows LWJGL natives only; account for the target platform when testing a launch.
