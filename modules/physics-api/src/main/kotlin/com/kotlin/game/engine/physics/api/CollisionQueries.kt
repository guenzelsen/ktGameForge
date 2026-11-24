package com.kotlin.game.engine.physics.api

import com.kotlin.game.engine.math.AABB
import com.kotlin.game.engine.math.Ray
import com.kotlin.game.engine.scene.GameObject

/** Collision information that systems may ask of the physics world without depending on its implementation. */
interface CollisionQueries {
    /** Returns all scene objects, including descendants. */
    fun objects(): List<GameObject>

    /**
     * Returns objects that might block a mover inside [region]. During the dynamic physics pass this uses a grid of
     * non-dynamic colliders plus a live scan of dynamic bodies; otherwise it scans every object.
     * Callers still filter and test exact bounds.
     */
    fun solidCandidates(region: AABB): Collection<GameObject>

    /** Records an overlap discovered while simulating, so the next contact diff sees it. */
    fun recordContact(
        a: GameObject,
        b: GameObject,
    )

    /** Returns the nearest pickable object hit by [ray] within [maxDistance]. */
    fun raycast(
        ray: Ray,
        maxDistance: Float = Float.MAX_VALUE,
    ): GameObject?

    /** Checks whether [box] intersects a solid collider other than [ignore]. */
    fun isColliding(
        box: AABB,
        ignore: GameObject?,
    ): Boolean
}
