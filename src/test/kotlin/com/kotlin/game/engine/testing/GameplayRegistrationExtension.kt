package com.kotlin.game.engine.testing

import com.kotlin.game.engine.gameplay.GameplayModule
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.ExtensionContext

/**
 * Registers the sample game's behaviors before every test class, like `main` does for the application, so scene
 * loading never depends on which test happened to build a `Simulation` first. Enabled through JUnit's extension
 * auto-detection (see `junit-platform.properties`).
 */
class GameplayRegistrationExtension : BeforeAllCallback {
    override fun beforeAll(context: ExtensionContext) = GameplayModule.register()
}
