# Troubleshooting

| Problem | What to do |
| --- | --- |
| Vulkan does not start | Read the error; install or update the Vulkan loader and graphics driver |
| `Unknown behavior '…'` when loading a scene | Mark the class with `@GameBehavior`, or add a built-in one to `GameplayModule.behaviors`. Open the game from the project overview, or start the editor from the game repository |
| `Only one Gradle module of a game can use annotations` | Move the annotated classes into one module, or register the others by hand in `KtGameForge.run` |
| `OutOfMemoryError: Metaspace` during a build | Set `org.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=1g` in `gradle.properties`, as the template does |
| `… is not a declared input action` | Mark the enum with `@GameInput` |
| `Component override schema does not cover …` | Add the new field to `ComponentProperties` |
| `Unknown … setting '…'` | The key is not listed for that component type, or the file is outdated |
| `Unsupported scene version` | The file uses an old format; there is no migration |
| `New layering violations` in `ArchitectureTest` | Depend on the other system's `api` package instead |
| `every source unit is covered by a rule` fails | Add your new package to `ALLOWED` |
| Vulkan shader edit has no effect | Run `scripts/compile-vulkan-shaders.sh` |
| `SIGSEGV` in `libjvm.so` from IntelliJ | Use the Gradle `run` task, not a generated `MainKt` configuration |
| No sound | The HUD names the reason |
