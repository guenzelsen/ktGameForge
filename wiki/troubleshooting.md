# Troubleshooting

| Problem | What to do |
| --- | --- |
| Vulkan does not start | Read the error; try `--legacy` |
| `Unknown behavior '…'` when loading a scene | Add it to `GameplayModule.behaviors`, or with `behavior` in `KtGameForge.run` |
| `Component override schema does not cover …` | Add the new field to `ComponentProperties` |
| `Unknown … setting '…'` | The key is not listed for that component type, or the file is outdated |
| `Unsupported scene version` | The file uses an old format; there is no migration |
| `New layering violations` in `ArchitectureTest` | Depend on the other system's `api` package instead |
| `every source unit is covered by a rule` fails | Add your new package to `ALLOWED` |
| Vulkan shader edit has no effect | Run `scripts/compile-vulkan-shaders.sh` |
| `SIGSEGV` in `libjvm.so` from IntelliJ | Use the Gradle `run` task, not a generated `MainKt` configuration |
| No sound | The HUD names the reason |
