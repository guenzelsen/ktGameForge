// Physics system: bodies, sweeps, broad phase, character controller. Other systems see only :physics-api.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val jomlVersion = rootProject.extra["jomlVersion"] as String
val imguiVersion = rootProject.extra["imguiVersion"] as String

dependencies {
    api(project(":physics-api"))
}
