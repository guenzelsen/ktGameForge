// GLFW window behavior shared by the OpenGL and Vulkan window adapters.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String

dependencies {
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-glfw")
}
