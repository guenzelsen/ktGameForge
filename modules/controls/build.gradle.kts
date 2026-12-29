// Player controls: input mapping, interaction, and the player control system.
dependencies {
    api(project(":scene"))
    api(project(":physics-api"))
    api(project(":kernel"))
    api(project(":platform-api"))
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.glfw)
}
