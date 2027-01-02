package io.github.guenzelsen.ktGameForge.input.api

/**
 * Makes the entries of an enum the input actions of the game. Every entry needs a [Binding]. Enum and entry names are
 * part of the player's saved key bindings, so renaming one drops them.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class GameInput
