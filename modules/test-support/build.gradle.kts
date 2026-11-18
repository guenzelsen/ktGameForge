// Test doubles for the engine ports, shared by the module tests.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val jomlVersion = rootProject.extra["jomlVersion"] as String
val imguiVersion = rootProject.extra["imguiVersion"] as String

dependencies {
    api(project(":graphics-api"))
    api(project(":platform-api"))
    api(project(":content"))
}
