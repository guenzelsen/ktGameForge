// Editor UI: ImGui lifecycle, panels, inspector, viewport tools, edit history.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val jomlVersion = rootProject.extra["jomlVersion"] as String
val imguiVersion = rootProject.extra["imguiVersion"] as String

dependencies {
    api(project(":content"))
    api(project(":scene"))
    implementation(project(":platform-api"))
    implementation(project(":physics-api"))
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-glfw")
    implementation("io.github.spair:imgui-java-binding:$imguiVersion")
    implementation("io.github.spair:imgui-java-lwjgl3:$imguiVersion")
    implementation("com.google.code.gson:gson:2.11.0")
    testImplementation(project(":test-support"))
}
