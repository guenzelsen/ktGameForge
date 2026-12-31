// The Gradle plugin of the engine and of games built on it, as its own build so both can include it.
rootProject.name = "build-logic"

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}
