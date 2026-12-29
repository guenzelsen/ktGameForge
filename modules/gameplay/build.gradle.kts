// The sample puzzle game: behaviors, puzzle system, HUD.
dependencies {
    api(project(":scene"))
    implementation(project(":platform-api"))
    api(project(":gameplay-api"))
    implementation(project(":physics-api"))
    implementation(libs.imgui.binding)
}
