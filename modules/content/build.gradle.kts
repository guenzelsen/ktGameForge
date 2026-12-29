// Content pipeline: scene document codec, asset manager and project catalog, persistence, prefabs, model loading, file stores.
dependencies {
    api(project(":scene"))
    implementation(libs.gson)
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.assimp)
    implementation(libs.lwjgl.stb)
}
