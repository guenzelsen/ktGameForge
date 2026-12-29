// Editor UI: ImGui lifecycle, panels, inspector, viewport tools, edit history.
dependencies {
    api(project(":content"))
    api(project(":scene"))
    implementation(project(":platform-api"))
    implementation(project(":physics-api"))
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.glfw)
    implementation(libs.imgui.binding)
    implementation(libs.imgui.lwjgl3)
    implementation(libs.gson)
    testImplementation(project(":test-support"))
}
