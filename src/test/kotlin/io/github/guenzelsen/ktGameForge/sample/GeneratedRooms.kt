package io.github.guenzelsen.ktGameForge.sample

import io.github.guenzelsen.ktGameForge.scene.ObjectFile

/** Level 2's objects and the ids its objectives refer to. */
class GeneratedRooms(
    val objects: List<ObjectFile>,
    val roomCheckpointIds: List<String>,
    val doorIds: List<String>,
)
