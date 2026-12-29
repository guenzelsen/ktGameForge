// OpenGL adapter for the graphics, window, and ImGui ports.
dependencies {
    api(project(":graphics-api"))
    api(project(":platform-api"))
    implementation(project(":platform-glfw"))
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.glfw)
    implementation(libs.lwjgl.opengl)
    implementation(libs.lwjgl.stb)
    implementation(libs.imgui.binding)
    implementation(libs.imgui.lwjgl3)
}
