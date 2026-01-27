plugins {
    kotlin("jvm") version "2.3.0"
    application
}

group = "org.example"
version = "1.0-SNAPSHOT"

kotlin {
    jvmToolchain(25)
}

repositories {
    mavenCentral()
}

val lwjglVersion = "3.4.0"
val jomlVersion = "1.10.8"
val imguiVersion = "1.90.0"

dependencies {
    // The Core LWJGL Platform
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))

    // The Modules
    implementation("org.lwjgl", "lwjgl")
    implementation("org.lwjgl", "lwjgl-glfw")   // Window management
    implementation("org.lwjgl", "lwjgl-opengl") // The Graphics API
    implementation("org.lwjgl", "lwjgl-stb")
    implementation("org.lwjgl", "lwjgl-assimp")

    // Native Binaries
    runtimeOnly("org.lwjgl", "lwjgl", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-glfw", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-opengl", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-stb", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-assimp", classifier = "natives-windows")

    // Math Library
    implementation("org.joml:joml:$jomlVersion")

    // Gui Framework
    implementation("io.github.spair:imgui-java-binding:${imguiVersion}")
    implementation("io.github.spair:imgui-java-lwjgl3:${imguiVersion}")
    implementation("io.github.spair:imgui-java-app:${imguiVersion}")
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("MainKt")
}
