---
name: imgui-editor
description: Extend or debug the ImGui scene hierarchy, inspector, and editor input in this Kotlin engine. Use for changes under gui or editor interactions; skip unrelated graphics and physics work.
---

# ImGui Editor

Inspect `GuiSystem`, `EditorUi`, `Input`, and the frame loop in `core/Main.kt` together when changing editor behavior.

- `GuiSystem` is initialized after `Window` and before `Input`. `Input` replaces GLFW callbacks and forwards events to the previous ImGui callbacks; preserve that chain when adding input handlers.
- Each frame starts with `gui.update()`, draws `editorUI.render()`, then calls `gui.render()`. Add editor windows and controls within that frame. Keep a stable per-object ImGui ID for repeated names; `GameObject.id` is available for this.
- The hierarchy walks `Scene.gameObjects` and children. Inspector controls edit the selected object's existing transform vectors and physics flags. Keep selection valid if a feature can delete or replace objects.
- Consult `GuiSystem.capturesKeyboard()` and `capturesMouse()` before new game shortcuts or pointer actions. The cursor lock also affects player controls, so check both UI focus and cursor mode for interactions.

Run `./gradlew build`; for UI changes, manually check selection, inspector edits, keyboard capture, and cursor toggle in a working desktop environment.
