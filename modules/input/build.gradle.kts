// GLFW adapter for the InputState port.
dependencies {
    api(project(":platform-api"))
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.glfw)
    implementation(libs.imgui.binding)
}
