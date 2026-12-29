// GLFW window behavior shared by the OpenGL and Vulkan window adapters.
dependencies {
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.glfw)
}
