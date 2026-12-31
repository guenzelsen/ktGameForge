# Add a component or setting

## A new setting on an existing component

Example: a `speed`-like value for behaviors.

| Step | File | Change |
| --- | --- | --- |
| 1 | `scene/ComponentFile.kt` | Add the field **with a default** (skip if a suitable field exists) |
| 2 | `document/ComponentProperties.kt` | Add the field name to the component's key list |
| 3 | `gui/ComponentInspector.kt` | Add the editor control |
| 4 | `document/SceneFiles.kt` | Validate the range in `validate` |
| 5 | your component | Read it from `config` |

Step 2 is required. Only listed keys are saved, loading rejects unlisted ones, and
`ComponentProperties.validateSchema()` fails if a `ComponentFile` field is in no list.

## A new component type

Use this when a behavior is not enough, for example for data a system reads.

1. Add the name to `scene/ComponentTypes.kt`, including the `ALL` set.
2. Create the class in `scene`, extending `Component`.
3. Create it in `Components.create` in `scene/Components.kt`.
4. Add its keys in `document/ComponentProperties.kt`.
5. Add it to the add-component list and draw its controls in `gui/ComponentInspector.kt`.
6. Add validation in `document/SceneFiles.kt`.
7. If it references assets, check `assets` and `persistence.ProjectExports` so validation and export follow
   the reference.
8. If it must be drawn, extend `graphics.port` and `scene/SceneRenderView.kt`; see
   [Rendering and ports](rendering.md).
9. Add a save/load test next to `src/test/kotlin/.../scene/ComponentPersistenceTest.kt`.
