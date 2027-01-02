---
name: imgui-editor
description: Extend or debug the ImGui editor of this Kotlin engine, such as the hierarchy, inspector, Assets panel, viewport, undo history, docking layout, and editor input or shortcuts. Use for changes in modules/editor or the gui package; skip unrelated rendering and physics work.
---

# ImGui Editor

Read "Scene data and editor state" in `docs/ARCHITECTURE.md` first. The code is in `modules/editor` (package `gui`); `core.EditorFrontend` in `modules/runtime` connects it to the frame loop.

## Where things go

- `EditorUi`: menu, hierarchy, inspector frame, scene settings. `ComponentInspector`: property editors per component. `AnimationInspector`: keyframe editor. `AssetBrowserPanel`: project assets. `EditorViewport`: viewport image, picking, camera, gizmos. `EditorDocuments`: scene and project files.
- Panels must not see graphics API handles. Draw images through `GuiSystem.image`, which takes a `ViewportSurface` or `TextureResource`.
- Hide controls that `GraphicsPort.capabilities` does not report, without changing the saved scene setting.

## Frame order

`EngineApplication.runFrame` polls input, calls `GuiSystem.update`, lets the frontend draw its UI, steps the simulation, draws the world and HUD, and ends with `GuiSystem.render`. Create ImGui windows only between `update` and `render`.

## Edits and undo

- Change the scene through `EditorSession.edit { }`, which records one undo step. For a drag or a text field, change the value live and call `commit()` once when the gesture ends.
- Both do nothing outside Edit mode. Play starts from a snapshot and Stop restores it.
- Undo, redo, Stop and scene replacement rebuild the runtime scene. Do not keep `GameObject` or `Component` references across them; keep the object ID and look it up again.
- Take snapshots with `EditorSession.snapshot`, which first restores a pose previewed by the animation scrubber.

## Input

- `GlfwInput` and the ImGui platform backend share the GLFW callbacks. `GlfwInput` keeps the previous callback, forwards events to it, and restores it on close. Preserve that chain.
- Editor shortcuts work only in Edit mode. Check `wantTextInput`, and window focus or hover, as `EditorUi.shortcuts` and `EditorViewport` do.
- While the cursor is captured, the keys belong to the game and ImGui keyboard navigation is off.
- Never let ImGui's GLFW backend poll the gamepad: imgui-java frees memory the JVM owns and the process crashes. Keep the order in `GuiSystem.update` and use `GuiSystem.feedGamepad`.

## Widgets

- Give repeated widgets a stable ID with `##` and the object or asset ID, or with `pushID`/`popID`.
- ImGui's text calls read `%` as a format. Do not pass them names or other text from scenes or users as the format; the game's menus use `gameplay.PlainText` for this.
- Use framebuffer pixels for the offscreen target and logical ImGui coordinates for picking.

## Verify

Run `./gradlew :editor:test`, then `./gradlew editorSmokeTest` on a desktop. Do not add `--project` to the smoke test; it expects the bundled scene. Check gizmo drags, text input and docking by hand with `./gradlew editSample`, since the smoke test does not cover them.
