plugins {
    kotlin("jvm") version "2.3.0"
    application
}

group = "org.example"
version = "1.0-SNAPSHOT"

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
}

val lwjglVersion = "3.4.0"
val jomlVersion = "1.10.8"

dependencies {
    // 1. The Core LWJGL Platform
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))

    // 2. The Modules we need
    implementation("org.lwjgl", "lwjgl")
    implementation("org.lwjgl", "lwjgl-glfw")   // Window management
    implementation("org.lwjgl", "lwjgl-opengl") // The Graphics API
    implementation("org.lwjgl", "lwjgl-stb")
    implementation("org.lwjgl", "lwjgl-assimp")

    // 3. The Native Binaries (Crucial!)
    runtimeOnly("org.lwjgl", "lwjgl", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-glfw", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-opengl", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-stb", classifier = "natives-windows")
    runtimeOnly("org.lwjgl", "lwjgl-assimp", classifier = "natives-windows")

    // 4. Math Library (Vectors, Matrices)
    implementation("org.joml:joml:$jomlVersion")
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("MainKt")
}
