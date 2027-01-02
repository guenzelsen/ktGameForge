plugins {
    `kotlin-dsl`
    alias(libs.plugins.ktlint)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.ksp.gradle)
}

kotlin {
    jvmToolchain(25)
}

gradlePlugin {
    plugins {
        create("ktGameForge") {
            id = "io.github.guenzelsen.kt-game-forge"
            implementationClass = "io.github.guenzelsen.ktGameForge.gradle.KtGameForgePlugin"
        }
    }
}
