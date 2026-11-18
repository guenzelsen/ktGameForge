// World model: scene graph, components, component lifecycle system, settings, and the render-scene adapter.
val lwjglVersion = rootProject.extra["lwjglVersion"] as String
val jomlVersion = rootProject.extra["jomlVersion"] as String
val imguiVersion = rootProject.extra["imguiVersion"] as String

dependencies {
    api(project(":kernel"))
    api(project(":graphics-api"))
}
