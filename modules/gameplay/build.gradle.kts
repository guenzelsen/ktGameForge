// The sample puzzle game: behaviors, puzzle system, HUD.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val jomlVersion = rootProject.extra["jomlVersion"] as String
val imguiVersion = rootProject.extra["imguiVersion"] as String

dependencies {
    api(project(":scene"))
    implementation(project(":platform-api"))
    api(project(":gameplay-api"))
    implementation(project(":physics-api"))
    implementation("io.github.spair:imgui-java-binding:$imguiVersion")
}
