// Content pipeline: scene document codec, asset manager and project catalog, persistence, prefabs, model loading, file stores.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val jomlVersion = rootProject.extra["jomlVersion"] as String
val imguiVersion = rootProject.extra["imguiVersion"] as String

dependencies {
    api(project(":scene"))
    implementation("com.google.code.gson:gson:2.11.0")
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-assimp")
    implementation("org.lwjgl:lwjgl-stb")
}
