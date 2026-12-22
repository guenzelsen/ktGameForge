// OpenAL adapter for the AudioOutput port; decodes WAV through the JDK and Ogg Vorbis through STB.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val lwjglNatives = rootProject.extra["lwjglNatives"] as String

dependencies {
    api(project(":platform-api"))
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-openal")
    implementation("org.lwjgl:lwjgl-stb")
    testRuntimeOnly("org.lwjgl", "lwjgl", classifier = lwjglNatives)
    testRuntimeOnly("org.lwjgl", "lwjgl-openal", classifier = lwjglNatives)
    testRuntimeOnly("org.lwjgl", "lwjgl-stb", classifier = lwjglNatives)
}

// Tests play into OpenAL Soft's silent backend, so they need no sound card and make no noise.
tasks.test { environment("ALSOFT_DRIVERS", "null") }
