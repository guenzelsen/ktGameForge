// KSP processor that turns the annotations in a game's code into its GameModule. Runs only while the game compiles.
dependencies {
    implementation(project(":scene"))
    implementation(libs.ksp.api)

    // Run the processor on small sources.
    testImplementation(libs.ksp.common)
    testImplementation(libs.ksp.embeddable)
}
