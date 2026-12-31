# Content, scenes and assets

## A project

```text
my-game/
  project.json          id, title, ordered levels, asset catalog
  assets/               imported models, textures, sounds, prefabs
  scenes/*.scene.json   the levels
```

Create one with **New Project** in the editor.

- **Scenes** are versioned JSON. Components are written as `type` plus `settings`.
- **Assets** are referenced as `asset:<UUID>`; bundled files use classpath paths such as
  `models/cactus_tall.obj`.
- **Prefabs** are single-root and one level deep. Linked instances record their property overrides.
- **Import** OBJ, glTF/GLB, PNG/JPEG, WAV and Ogg Vorbis through the Assets panel.
- **Validate / Export Project** checks all references and writes a playable copy.

## Who owns GPU resources

`AssetManager` uploads, caches and closes meshes, textures and skyboxes. Scene objects only *refer* to
them. Do not close a resource from a component or a system.

## Changing a file format

There are no migrations. If you change a format:

1. Change the codec and validation (`document`).
2. Convert the bundled files in `src/main/resources` and `samples/` in the same change.
3. Old data must fail with a clear error.
4. Update `docs/ARCHITECTURE.md`.

A new field with a default value is not a format break: missing values take the default.
