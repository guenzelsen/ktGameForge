// OpenAL adapter for the AudioOutput port; decodes WAV through the JDK and Ogg Vorbis through STB.
val lwjglNatives = rootProject.extra["lwjglNatives"] as String

dependencies {
    api(project(":platform-api"))
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.openal)
    implementation(libs.lwjgl.stb)
    testRuntimeOnly(variantOf(libs.lwjgl.core) { classifier(lwjglNatives) })
    testRuntimeOnly(variantOf(libs.lwjgl.openal) { classifier(lwjglNatives) })
    testRuntimeOnly(variantOf(libs.lwjgl.stb) { classifier(lwjglNatives) })
}

// Tests play into OpenAL Soft's silent backend, so they need no sound card and make no noise.
tasks.test { environment("ALSOFT_DRIVERS", "null") }
